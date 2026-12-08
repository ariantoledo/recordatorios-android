package com.teclab.recordatorios.data

import com.teclab.recordatorios.data.local.EjecutorTransacciones
import com.teclab.recordatorios.data.local.RecordatorioDao
import com.teclab.recordatorios.data.local.RecordatorioEntity
import com.teclab.recordatorios.data.local.SyncStatus
import com.teclab.recordatorios.data.prefs.OrdenListado
import com.teclab.recordatorios.data.prefs.PreferenciasRepository
import com.teclab.recordatorios.data.remote.FuenteRemota
import com.teclab.recordatorios.data.remote.RecordatorioDto
import com.teclab.recordatorios.data.remote.ResultadoRemoto
import com.teclab.recordatorios.data.remote.esReintentable
import com.teclab.recordatorios.model.Recordatorio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.io.IOException
import java.time.LocalDate
import java.util.UUID

/**
 * Repositorio local-first con cuentas de usuario.
 *
 * - Room es la fuente de verdad: la interfaz solo lee de la base y se entera de los cambios por Flow.
 * - Todo registro pertenece a una cuenta (uid) y las consultas siempre filtran por la cuenta activa.
 * - Toda escritura se aplica primero en Room y queda marcada (PENDING / PENDING_DELETE).
 * - La sincronización envía lo pendiente a la fuente remota (Firestore) y luego incorpora lo remoto,
 *   sin crear registros nuevos para lo que ya existe: el identificador estable es el clientId.
 * - Los errores del proveedor se interpretan aquí; hacia arriba solo salen estados recuperables.
 */
class RecordatoriosRepositoryLocalFirst(
    private val dao: RecordatorioDao,
    private val remota: FuenteRemota,
    private val preferencias: PreferenciasRepository,
    private val transacciones: EjecutorTransacciones,
    private val alcance: CoroutineScope,
    /** uid de la cuenta activa (null = sin sesión). */
    private val uidActual: StateFlow<String?>,
    private val reloj: () -> Long = { System.currentTimeMillis() },
    private val generarClientId: () -> String = { UUID.randomUUID().toString() },
    private val sincronizarAlCambiar: Boolean = true,
    private val maxIntentos: Int = MAX_INTENTOS
) : RecordatoriosRepository, ControlSimulacion {

    private data class InternoSync(
        val enCurso: Boolean = false,
        val ultimoResultado: ResultadoSincronizacion? = null,
        val ultimaMs: Long? = null
    )

    /** Una sola sincronización a la vez, aunque varios eventos la pidan al mismo tiempo. */
    private val candado = Mutex()
    private val interno = MutableStateFlow(InternoSync())

    @Volatile
    private var fallarCarga = false

    @Volatile
    private var fallarGuardado = false

    private fun requerirUid(): String =
        uidActual.value ?: throw IllegalStateException("No hay una sesión activa")

    // ================= Lectura (siempre desde Room, solo de la cuenta activa) =================

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarRecordatorios(): Flow<List<Recordatorio>> = flow {
        if (fallarCarga) {
            fallarCarga = false
            throw IOException("Fallo de lectura simulado")
        }
        emitAll(
            uidActual.flatMapLatest { uid ->
                if (uid == null) {
                    flowOf(emptyList())
                } else {
                    preferencias.preferencias.flatMapLatest { p ->
                        dao.observarFiltrado(
                            uid = uid,
                            ocultarCompletados = if (p.mostrarCompletados) 0 else 1,
                            prioridad = p.filtroPrioridad.nivel
                        ).map { filas -> ordenar(filas.map { it.aDominio() }, p.orden) }
                    }
                }
            }
        )
    }

    private fun ordenar(lista: List<Recordatorio>, orden: OrdenListado): List<Recordatorio> = when (orden) {
        OrdenListado.RECIENTES -> lista // la consulta ya viene ordenada por última modificación
        OrdenListado.PRIORIDAD -> lista.sortedByDescending { it.prioridad.nivel }
        OrdenListado.TITULO -> lista.sortedBy { it.titulo.lowercase() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarRecordatorio(id: Int): Flow<Recordatorio?> =
        uidActual.flatMapLatest { uid ->
            if (uid == null) flowOf(null) else dao.observarPorId(uid, id).map { it?.aDominio() }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarEstadoSincronizacion(): Flow<EstadoSincronizacion> =
        uidActual.flatMapLatest { uid ->
            if (uid == null) {
                flowOf(EstadoSincronizacion())
            } else {
                combine(interno, dao.contarPendientes(uid), dao.contarConError(uid)) { i, pendientes, errores ->
                    EstadoSincronizacion(
                        enCurso = i.enCurso,
                        pendientes = pendientes,
                        conError = errores,
                        ultimoResultado = i.ultimoResultado,
                        ultimaSincronizacionMs = i.ultimaMs
                    )
                }
            }
        }

    // ================= Escritura (primero Room) =================

    override suspend fun guardarRecordatorio(recordatorio: Recordatorio): Recordatorio {
        if (fallarGuardado) {
            fallarGuardado = false
            throw IOException("Fallo de almacenamiento simulado")
        }
        val uid = requerirUid()
        val entidad = nuevaEntidad(recordatorio, uid, generarClientId(), reloj())
        val id = dao.insertar(entidad).toInt()
        programarSincronizacion()
        return entidad.copy(id = id).aDominio()
    }

    override suspend fun actualizarRecordatorio(recordatorio: Recordatorio) {
        val uid = requerirUid()
        val existente = dao.obtenerPorId(uid, recordatorio.id) ?: return
        dao.actualizar(recordatorio.volcarEn(existente, reloj()))
        programarSincronizacion()
    }

    override suspend fun eliminarRecordatorio(id: Int) {
        dao.marcarParaEliminar(requerirUid(), id, reloj())
        programarSincronizacion()
    }

    private fun programarSincronizacion() {
        if (sincronizarAlCambiar) alcance.launch { sincronizar() }
    }

    // ================= Sincronización =================

    override suspend fun sincronizar(reintentarErrores: Boolean): ResultadoSincronizacion {
        val uid = uidActual.value ?: return ResultadoSincronizacion.Fallida(MotivoFallo.SIN_SESION)
        // Si ya hay una en curso no se inicia otra: evita enviar la misma operación dos veces.
        if (!candado.tryLock()) return ResultadoSincronizacion.OmitidaEnCurso
        try {
            interno.update { it.copy(enCurso = true) }
            val resultado = ejecutarSincronizacion(uid, reintentarErrores)
            interno.update { it.copy(enCurso = false, ultimoResultado = resultado, ultimaMs = reloj()) }
            return resultado
        } finally {
            interno.update { it.copy(enCurso = false) }
            candado.unlock()
        }
    }

    private suspend fun ejecutarSincronizacion(uid: String, reintentarErrores: Boolean): ResultadoSincronizacion {
        if (reintentarErrores) dao.reintentarConError(uid)

        // 1) Enviar lo pendiente, en el orden en que se creó o modificó.
        var enviados = 0
        var rechazadas = 0
        for (fila in dao.obtenerPendientes(uid)) {
            val resultado = enviar(uid, fila)
            when {
                resultado is ResultadoRemoto.Exito<*> -> enviados++
                cortaLaSincronizacion(resultado) -> {
                    // Sin red, servidor caído o sesión no reconocida: se conserva todo y se reintenta luego.
                    registrarFallo(uid, fila, resultado, definitivo = false)
                    return ResultadoSincronizacion.Fallida(motivoDe(resultado))
                }
                else -> {
                    // El servicio rechazó este registro: queda en ERROR y se sigue con los demás.
                    registrarFallo(uid, fila, resultado, definitivo = true)
                    rechazadas++
                }
            }
        }

        // 2) Incorporar lo que hay en el servicio.
        return when (val remoto = remota.listar(uid)) {
            is ResultadoRemoto.Exito -> {
                val recibidos = fusionar(uid, remoto.dato)
                if (rechazadas > 0) ResultadoSincronizacion.Fallida(MotivoFallo.SOLICITUD_INVALIDA)
                else ResultadoSincronizacion.Exitosa(enviados, recibidos)
            }
            else -> ResultadoSincronizacion.Fallida(motivoDe(remoto))
        }
    }

    private suspend fun enviar(uid: String, fila: RecordatorioEntity): ResultadoRemoto<*> =
        if (fila.syncStatus == SyncStatus.PENDING_DELETE) eliminarRemoto(uid, fila) else guardarRemoto(uid, fila)

    private suspend fun guardarRemoto(uid: String, fila: RecordatorioEntity): ResultadoRemoto<*> {
        val resultado = remota.guardar(uid, fila.aDto())
        // Se actualiza la MISMA fila: nunca se inserta otra. Solo pasa a SYNCED si no cambió mientras se enviaba.
        if (resultado is ResultadoRemoto.Exito) dao.marcarSincronizado(uid, fila.id, fila.actualizadoEn)
        return resultado
    }

    private suspend fun eliminarRemoto(uid: String, fila: RecordatorioEntity): ResultadoRemoto<*> {
        val resultado = remota.eliminar(uid, fila.clientId)
        if (resultado is ResultadoRemoto.Exito) dao.eliminarPorId(uid, fila.id)
        return resultado
    }

    /** 401 (sesión no reconocida) corta igual que la falta de red: no es culpa del registro. */
    private fun cortaLaSincronizacion(resultado: ResultadoRemoto<*>): Boolean =
        resultado.esReintentable || esSesionNoReconocida(resultado)

    private fun esSesionNoReconocida(resultado: ResultadoRemoto<*>): Boolean =
        resultado is ResultadoRemoto.SolicitudInvalida && resultado.codigo == 401

    private suspend fun registrarFallo(
        uid: String,
        fila: RecordatorioEntity,
        resultado: ResultadoRemoto<*>,
        definitivo: Boolean
    ) {
        // Estar sin conexión (o sin sesión) no consume intentos: no es culpa del registro ni del servidor.
        val noConsume = resultado is ResultadoRemoto.SinConexion || esSesionNoReconocida(resultado)
        val intentos = if (noConsume) fila.intentos else fila.intentos + 1
        val marcarError = definitivo || intentos >= maxIntentos
        dao.registrarFallo(
            uid = uid,
            id = fila.id,
            intentos = intentos,
            error = describir(resultado),
            marcarError = if (marcarError) 1 else 0,
            version = fila.actualizadoEn
        )
    }

    /**
     * Incorpora lo recibido sin duplicar: cada DTO se busca por clientId y, si ya existe, se actualiza
     * esa fila; solo lo desconocido se inserta. Los cambios locales pendientes no se pisan, y las
     * bajas pendientes no se "resucitan".
     */
    private suspend fun fusionar(uid: String, remotos: List<RecordatorioDto>): Int = transacciones.enTransaccion {
        var cambios = 0
        val idsRemotos = HashSet<String>()

        for (dto in remotos) {
            idsRemotos += dto.clientId
            val local = dao.obtenerPorClientId(uid, dto.clientId)
            when {
                local == null -> {
                    dao.insertar(dto.aEntidad(uid, null))
                    cambios++
                }
                local.syncStatus == SyncStatus.SYNCED && dto.actualizadoEn > local.actualizadoEn -> {
                    dao.actualizar(dto.aEntidad(uid, local))
                    cambios++
                }
            }
        }

        // Lo que estaba sincronizado y ya no existe en el servicio fue eliminado desde otro dispositivo.
        for (local in dao.obtenerSincronizados(uid)) {
            if (local.clientId !in idsRemotos) {
                dao.eliminarPorId(uid, local.id)
                cambios++
            }
        }
        cambios
    }

    private fun motivoDe(resultado: ResultadoRemoto<*>): MotivoFallo = when (resultado) {
        is ResultadoRemoto.SinConexion -> MotivoFallo.SIN_CONEXION
        is ResultadoRemoto.Timeout -> MotivoFallo.TIMEOUT
        is ResultadoRemoto.ErrorServidor -> MotivoFallo.ERROR_SERVIDOR
        is ResultadoRemoto.SolicitudInvalida -> when (resultado.codigo) {
            401 -> MotivoFallo.SIN_SESION
            403 -> MotivoFallo.ACCESO_DENEGADO
            else -> MotivoFallo.SOLICITUD_INVALIDA
        }
        else -> MotivoFallo.RESPUESTA_INVALIDA
    }

    private fun describir(resultado: ResultadoRemoto<*>): String = when (resultado) {
        is ResultadoRemoto.SinConexion -> "Sin conexión"
        is ResultadoRemoto.Timeout -> "El servicio no respondió a tiempo"
        is ResultadoRemoto.ErrorServidor -> "Error del servidor (${resultado.codigo})"
        is ResultadoRemoto.SolicitudInvalida -> when (resultado.codigo) {
            401 -> "Sesión no reconocida por el servicio"
            403 -> "Acceso denegado por las reglas de seguridad"
            else -> "Solicitud rechazada (${resultado.codigo})"
        }
        else -> "Respuesta inválida del servicio"
    }

    // ================= Sesión y seguridad =================

    override suspend fun alCerrarSesion(uid: String) {
        dao.eliminarSincronizados(uid)
    }

    override suspend fun probarAccesoAjeno(uidAjeno: String): ResultadoPruebaAcceso =
        when (val resultado = remota.probarAccesoAjeno(uidAjeno)) {
            is ResultadoRemoto.Exito -> ResultadoPruebaAcceso.Permitido(resultado.dato)
            is ResultadoRemoto.SolicitudInvalida ->
                if (resultado.codigo == 401 || resultado.codigo == 403) ResultadoPruebaAcceso.Denegado(resultado.codigo)
                else ResultadoPruebaAcceso.NoConcluyente(motivoDe(resultado))
            else -> ResultadoPruebaAcceso.NoConcluyente(motivoDe(resultado))
        }

    // ================= Simulación (menú de la pantalla de listado, solo flavor dev) =================

    override suspend fun usarDatosDeEjemplo() {
        val uid = requerirUid()
        transacciones.enTransaccion {
            recordatoriosSimulados(LocalDate.now()).forEachIndexed { indice, ejemplo ->
                // clientId fijo por cuenta: pulsar la opción varias veces no genera duplicados.
                val clientId = "ejemplo-${uid.take(8)}-${indice + 1}"
                val ahora = reloj() + indice
                val existente = dao.obtenerPorClientId(uid, clientId)
                when {
                    existente == null -> dao.insertar(nuevaEntidad(ejemplo, uid, clientId, ahora))
                    existente.syncStatus == SyncStatus.PENDING_DELETE ->
                        dao.actualizar(ejemplo.volcarEn(existente, ahora))
                    else -> Unit
                }
            }
        }
        programarSincronizacion()
    }

    override suspend fun usarListaVacia() {
        dao.marcarTodosParaEliminar(requerirUid(), reloj())
        programarSincronizacion()
    }

    override fun fallarProximaCarga() {
        fallarCarga = true
    }

    override fun fallarProximoGuardado() {
        fallarGuardado = true
    }

    companion object {
        const val MAX_INTENTOS = 5
    }
}

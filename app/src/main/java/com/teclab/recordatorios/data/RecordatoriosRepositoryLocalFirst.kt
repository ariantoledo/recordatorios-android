package com.teclab.recordatorios.data

import com.teclab.recordatorios.data.local.EjecutorTransacciones
import com.teclab.recordatorios.data.local.RecordatorioDao
import com.teclab.recordatorios.data.local.RecordatorioEntity
import com.teclab.recordatorios.data.local.SyncStatus
import com.teclab.recordatorios.data.prefs.OrdenListado
import com.teclab.recordatorios.data.prefs.PreferenciasRepository
import com.teclab.recordatorios.data.remote.RecordatorioDto
import com.teclab.recordatorios.data.remote.RecordatoriosApi
import com.teclab.recordatorios.data.remote.ResultadoRemoto
import com.teclab.recordatorios.data.remote.esReintentable
import com.teclab.recordatorios.data.remote.llamarServicio
import com.teclab.recordatorios.data.remote.llamarServicioSinCuerpo
import com.teclab.recordatorios.model.Recordatorio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.io.IOException
import java.time.LocalDate
import java.util.UUID

/**
 * Repositorio local-first.
 *
 * - Room es la fuente de verdad: la interfaz solo lee de la base y se entera de los cambios por Flow.
 * - Toda escritura se aplica primero en Room y queda marcada (PENDING / PENDING_DELETE).
 * - La sincronización envía lo pendiente al servicio y luego incorpora lo remoto, sin crear
 *   registros nuevos para lo que ya existe (ver "Estrategia anti-duplicados" en el informe).
 * - Los errores de red se interpretan aquí; hacia arriba solo salen estados recuperables.
 */
class RecordatoriosRepositoryLocalFirst(
    private val dao: RecordatorioDao,
    private val api: RecordatoriosApi,
    private val preferencias: PreferenciasRepository,
    private val transacciones: EjecutorTransacciones,
    private val alcance: CoroutineScope,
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

    // ================= Lectura (siempre desde Room) =================

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarRecordatorios(): Flow<List<Recordatorio>> = flow {
        if (fallarCarga) {
            fallarCarga = false
            throw IOException("Fallo de lectura simulado")
        }
        emitAll(
            preferencias.preferencias.flatMapLatest { p ->
                dao.observarFiltrado(
                    ocultarCompletados = if (p.mostrarCompletados) 0 else 1,
                    prioridad = p.filtroPrioridad.nivel
                ).map { filas -> ordenar(filas.map { it.aDominio() }, p.orden) }
            }
        )
    }

    private fun ordenar(lista: List<Recordatorio>, orden: OrdenListado): List<Recordatorio> = when (orden) {
        OrdenListado.RECIENTES -> lista // la consulta ya viene ordenada por última modificación
        OrdenListado.PRIORIDAD -> lista.sortedByDescending { it.prioridad.nivel }
        OrdenListado.TITULO -> lista.sortedBy { it.titulo.lowercase() }
    }

    override fun observarRecordatorio(id: Int): Flow<Recordatorio?> =
        dao.observarPorId(id).map { it?.aDominio() }

    override fun observarEstadoSincronizacion(): Flow<EstadoSincronizacion> =
        combine(interno, dao.contarPendientes(), dao.contarConError()) { i, pendientes, errores ->
            EstadoSincronizacion(
                enCurso = i.enCurso,
                pendientes = pendientes,
                conError = errores,
                ultimoResultado = i.ultimoResultado,
                ultimaSincronizacionMs = i.ultimaMs
            )
        }

    // ================= Escritura (primero Room) =================

    override suspend fun guardarRecordatorio(recordatorio: Recordatorio): Recordatorio {
        if (fallarGuardado) {
            fallarGuardado = false
            throw IOException("Fallo de almacenamiento simulado")
        }
        val entidad = nuevaEntidad(recordatorio, generarClientId(), reloj())
        val id = dao.insertar(entidad).toInt()
        programarSincronizacion()
        return entidad.copy(id = id).aDominio()
    }

    override suspend fun actualizarRecordatorio(recordatorio: Recordatorio) {
        val existente = dao.obtenerPorId(recordatorio.id) ?: return
        dao.actualizar(recordatorio.volcarEn(existente, reloj()))
        programarSincronizacion()
    }

    override suspend fun eliminarRecordatorio(id: Int) {
        dao.marcarParaEliminar(id, reloj())
        programarSincronizacion()
    }

    private fun programarSincronizacion() {
        if (sincronizarAlCambiar) alcance.launch { sincronizar() }
    }

    // ================= Sincronización =================

    override suspend fun sincronizar(reintentarErrores: Boolean): ResultadoSincronizacion {
        // Si ya hay una en curso no se inicia otra: evita enviar la misma operación dos veces.
        if (!candado.tryLock()) return ResultadoSincronizacion.OmitidaEnCurso
        try {
            interno.update { it.copy(enCurso = true) }
            val resultado = ejecutarSincronizacion(reintentarErrores)
            interno.update { it.copy(enCurso = false, ultimoResultado = resultado, ultimaMs = reloj()) }
            return resultado
        } finally {
            interno.update { it.copy(enCurso = false) }
            candado.unlock()
        }
    }

    private suspend fun ejecutarSincronizacion(reintentarErrores: Boolean): ResultadoSincronizacion {
        if (reintentarErrores) dao.reintentarConError()

        // 1) Enviar lo pendiente, en el orden en que se creó o modificó.
        var enviados = 0
        var rechazadas = 0
        for (fila in dao.obtenerPendientes()) {
            val resultado = enviar(fila)
            when {
                resultado is ResultadoRemoto.Exito<*> -> enviados++
                resultado.esReintentable -> {
                    // Sin red o servidor caído: se conserva todo y se corta; se reintentará luego.
                    registrarFallo(fila, resultado, definitivo = false)
                    return ResultadoSincronizacion.Fallida(motivoDe(resultado))
                }
                else -> {
                    // El servicio rechazó este registro: queda en ERROR y se sigue con los demás.
                    registrarFallo(fila, resultado, definitivo = true)
                    rechazadas++
                }
            }
        }

        // 2) Incorporar lo que hay en el servicio.
        return when (val remoto = llamarServicio { api.listar() }) {
            is ResultadoRemoto.Exito -> {
                val recibidos = fusionar(remoto.dato)
                if (rechazadas > 0) ResultadoSincronizacion.Fallida(MotivoFallo.SOLICITUD_INVALIDA)
                else ResultadoSincronizacion.Exitosa(enviados, recibidos)
            }
            else -> ResultadoSincronizacion.Fallida(motivoDe(remoto))
        }
    }

    private suspend fun enviar(fila: RecordatorioEntity): ResultadoRemoto<*> = when {
        fila.syncStatus == SyncStatus.PENDING_DELETE -> eliminarRemoto(fila)
        fila.remoteId == null -> crearRemoto(fila)
        else -> actualizarRemoto(fila, fila.remoteId)
    }

    private suspend fun crearRemoto(fila: RecordatorioEntity): ResultadoRemoto<*> {
        val resultado = llamarServicio { api.crear(fila.aDto()) }
        if (resultado !is ResultadoRemoto.Exito) return resultado
        val remoteId = resultado.dato.id ?: return ResultadoRemoto.RespuestaInvalida
        // Se actualiza la MISMA fila: nunca se inserta otra.
        dao.marcarSincronizado(fila.id, remoteId, fila.actualizadoEn)
        return resultado
    }

    private suspend fun actualizarRemoto(fila: RecordatorioEntity, remoteId: Long): ResultadoRemoto<*> {
        val resultado = llamarServicio { api.actualizar(remoteId, fila.aDto()) }
        if (resultado is ResultadoRemoto.Exito) dao.marcarSincronizado(fila.id, remoteId, fila.actualizadoEn)
        return resultado
    }

    private suspend fun eliminarRemoto(fila: RecordatorioEntity): ResultadoRemoto<*> {
        val remoteId = fila.remoteId
        val resultado = if (remoteId != null) {
            llamarServicioSinCuerpo { api.eliminar(remoteId) }
        } else {
            llamarServicioSinCuerpo { api.eliminarPorClientId(fila.clientId) }
        }
        // 404 significa que ya no existe en el servicio: la baja está lograda igualmente.
        val lograda = resultado is ResultadoRemoto.Exito ||
            (resultado is ResultadoRemoto.SolicitudInvalida && resultado.codigo == 404)
        if (lograda) {
            dao.eliminarPorId(fila.id)
            return ResultadoRemoto.Exito(Unit)
        }
        return resultado
    }

    private suspend fun registrarFallo(fila: RecordatorioEntity, resultado: ResultadoRemoto<*>, definitivo: Boolean) {
        // Estar sin conexión no consume intentos: no es culpa del registro ni del servidor.
        val intentos = if (resultado is ResultadoRemoto.SinConexion) fila.intentos else fila.intentos + 1
        val marcarError = definitivo || intentos >= maxIntentos
        dao.registrarFallo(
            id = fila.id,
            intentos = intentos,
            error = describir(resultado),
            marcarError = if (marcarError) 1 else 0,
            version = fila.actualizadoEn
        )
    }

    /**
     * Incorpora lo recibido sin duplicar: cada DTO se busca por clientId (o por remoteId) y, si ya
     * existe, se actualiza esa fila; solo lo desconocido se inserta. Los cambios locales pendientes
     * no se pisan, y las bajas pendientes no se "resucitan".
     */
    private suspend fun fusionar(remotos: List<RecordatorioDto>): Int = transacciones.enTransaccion {
        var cambios = 0
        val idsRemotos = HashSet<Long>()

        for (dto in remotos) {
            val remoteId = dto.id ?: continue
            idsRemotos += remoteId
            val local = dao.obtenerPorClientId(dto.clientId) ?: dao.obtenerPorRemoteId(remoteId)

            when {
                local == null -> {
                    dao.insertar(dto.aEntidad(null))
                    cambios++
                }
                local.syncStatus == SyncStatus.SYNCED && dto.actualizadoEn > local.actualizadoEn -> {
                    dao.actualizar(dto.aEntidad(local))
                    cambios++
                }
                local.remoteId == null -> {
                    // Llegó al servicio pero no se alcanzó a confirmar: se vincula sin crear otra fila.
                    dao.actualizar(local.copy(remoteId = remoteId))
                }
            }
        }

        // Lo que estaba sincronizado y ya no existe en el servicio fue eliminado en otro lugar.
        for (local in dao.obtenerSincronizados()) {
            val remoteId = local.remoteId ?: continue
            if (remoteId !in idsRemotos) {
                dao.eliminarPorId(local.id)
                cambios++
            }
        }
        cambios
    }

    private fun motivoDe(resultado: ResultadoRemoto<*>): MotivoFallo = when (resultado) {
        is ResultadoRemoto.SinConexion -> MotivoFallo.SIN_CONEXION
        is ResultadoRemoto.Timeout -> MotivoFallo.TIMEOUT
        is ResultadoRemoto.ErrorServidor -> MotivoFallo.ERROR_SERVIDOR
        is ResultadoRemoto.SolicitudInvalida -> MotivoFallo.SOLICITUD_INVALIDA
        else -> MotivoFallo.RESPUESTA_INVALIDA
    }

    private fun describir(resultado: ResultadoRemoto<*>): String = when (resultado) {
        is ResultadoRemoto.SinConexion -> "Sin conexión"
        is ResultadoRemoto.Timeout -> "El servicio no respondió a tiempo"
        is ResultadoRemoto.ErrorServidor -> "Error del servidor (${resultado.codigo})"
        is ResultadoRemoto.SolicitudInvalida -> "Solicitud rechazada (${resultado.codigo})"
        else -> "Respuesta inválida del servicio"
    }

    // ================= Simulación (menú de la pantalla de listado) =================

    override suspend fun usarDatosDeEjemplo() {
        transacciones.enTransaccion {
            recordatoriosSimulados(LocalDate.now()).forEachIndexed { indice, ejemplo ->
                // clientId fijo: pulsar la opción varias veces no genera duplicados.
                val clientId = "ejemplo-${indice + 1}"
                val ahora = reloj() + indice
                val existente = dao.obtenerPorClientId(clientId)
                when {
                    existente == null -> dao.insertar(nuevaEntidad(ejemplo, clientId, ahora))
                    existente.syncStatus == SyncStatus.PENDING_DELETE ->
                        dao.actualizar(ejemplo.volcarEn(existente, ahora))
                    else -> Unit
                }
            }
        }
        programarSincronizacion()
    }

    override suspend fun usarListaVacia() {
        dao.marcarTodosParaEliminar(reloj())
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

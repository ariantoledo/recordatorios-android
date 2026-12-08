package com.teclab.recordatorios

import com.teclab.recordatorios.data.local.EstadoDb
import com.teclab.recordatorios.data.local.RecordatorioDao
import com.teclab.recordatorios.data.local.RecordatorioEntity
import com.teclab.recordatorios.data.local.SyncStatus
import com.teclab.recordatorios.data.prefs.FiltroPrioridad
import com.teclab.recordatorios.data.prefs.OrdenListado
import com.teclab.recordatorios.data.prefs.PreferenciasRepository
import com.teclab.recordatorios.data.prefs.PreferenciasUsuario
import com.teclab.recordatorios.data.prefs.TemaApp
import com.teclab.recordatorios.data.remote.FuenteRemota
import com.teclab.recordatorios.data.remote.RecordatorioDto
import com.teclab.recordatorios.data.remote.ResultadoRemoto
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** DAO en memoria que reproduce las consultas de Room, siempre acotadas a la cuenta (uid). */
class DaoFalso : RecordatorioDao {
    private val filas = MutableStateFlow<List<RecordatorioEntity>>(emptyList())
    private var siguienteId = 1

    val actuales: List<RecordatorioEntity> get() = filas.value

    fun deCuenta(uid: String) = filas.value.filter { it.ownerUid == uid }

    private fun visibles(uid: String, lista: List<RecordatorioEntity>) = lista
        .filter { it.ownerUid == uid && it.syncStatus != SyncStatus.PENDING_DELETE }
        .sortedWith(compareByDescending<RecordatorioEntity> { it.actualizadoEn }.thenByDescending { it.id })

    override fun observarTodos(uid: String): Flow<List<RecordatorioEntity>> = filas.map { visibles(uid, it) }

    override fun observarFiltrado(uid: String, ocultarCompletados: Int, prioridad: Int): Flow<List<RecordatorioEntity>> =
        observarTodos(uid).map { lista ->
            lista.filter {
                (ocultarCompletados == 0 || it.estado != EstadoDb.COMPLETADO) &&
                    (prioridad == 0 || it.prioridad == prioridad)
            }
        }

    override fun observarPorCategoria(uid: String, categoriaId: String): Flow<List<RecordatorioEntity>> =
        observarTodos(uid).map { lista -> lista.filter { it.categoriaId == categoriaId } }

    override fun observarPorId(uid: String, id: Int): Flow<RecordatorioEntity?> =
        filas.map { lista ->
            lista.firstOrNull { it.id == id && it.ownerUid == uid && it.syncStatus != SyncStatus.PENDING_DELETE }
        }

    private fun esPendiente(it: RecordatorioEntity) =
        it.syncStatus == SyncStatus.PENDING || it.syncStatus == SyncStatus.PENDING_DELETE

    override fun contarPendientes(uid: String): Flow<Int> =
        filas.map { lista -> lista.count { it.ownerUid == uid && esPendiente(it) } }

    override fun contarConError(uid: String): Flow<Int> =
        filas.map { lista -> lista.count { it.ownerUid == uid && it.syncStatus == SyncStatus.ERROR } }

    override suspend fun obtenerPorId(uid: String, id: Int): RecordatorioEntity? =
        filas.value.firstOrNull { it.id == id && it.ownerUid == uid }

    override suspend fun obtenerPorClientId(uid: String, clientId: String): RecordatorioEntity? =
        filas.value.firstOrNull { it.clientId == clientId && it.ownerUid == uid }

    override suspend fun obtenerPendientes(uid: String): List<RecordatorioEntity> = filas.value
        .filter { it.ownerUid == uid && esPendiente(it) }
        .sortedWith(compareBy<RecordatorioEntity> { it.actualizadoEn }.thenBy { it.id })

    override suspend fun obtenerSincronizados(uid: String): List<RecordatorioEntity> =
        filas.value.filter { it.ownerUid == uid && it.syncStatus == SyncStatus.SYNCED }

    override suspend fun insertar(entidad: RecordatorioEntity): Long {
        // Reproduce el índice único de client_id.
        check(filas.value.none { it.clientId == entidad.clientId }) { "UNIQUE constraint failed: client_id" }
        val id = siguienteId++
        filas.update { it + entidad.copy(id = id) }
        return id.toLong()
    }

    override suspend fun actualizar(entidad: RecordatorioEntity): Int {
        filas.update { lista -> lista.map { if (it.id == entidad.id) entidad else it } }
        return 1
    }

    override suspend fun eliminarPorId(uid: String, id: Int): Int {
        filas.update { lista -> lista.filter { !(it.id == id && it.ownerUid == uid) } }
        return 1
    }

    override suspend fun marcarParaEliminar(uid: String, id: Int, ahora: Long): Int {
        filas.update { lista ->
            lista.map {
                if (it.id == id && it.ownerUid == uid)
                    it.copy(syncStatus = SyncStatus.PENDING_DELETE, actualizadoEn = ahora, intentos = 0, ultimoError = null)
                else it
            }
        }
        return 1
    }

    override suspend fun marcarTodosParaEliminar(uid: String, ahora: Long): Int {
        filas.update { lista ->
            lista.map {
                if (it.ownerUid == uid && it.syncStatus != SyncStatus.PENDING_DELETE) {
                    it.copy(syncStatus = SyncStatus.PENDING_DELETE, actualizadoEn = ahora, intentos = 0, ultimoError = null)
                } else it
            }
        }
        return 1
    }

    override suspend fun marcarSincronizado(uid: String, id: Int, version: Long): Int {
        filas.update { lista ->
            lista.map {
                if (it.id != id || it.ownerUid != uid) it else it.copy(
                    intentos = 0,
                    ultimoError = null,
                    syncStatus = when {
                        it.syncStatus == SyncStatus.PENDING_DELETE -> SyncStatus.PENDING_DELETE
                        it.actualizadoEn == version -> SyncStatus.SYNCED
                        else -> SyncStatus.PENDING
                    }
                )
            }
        }
        return 1
    }

    override suspend fun registrarFallo(
        uid: String, id: Int, intentos: Int, error: String, marcarError: Int, version: Long
    ): Int {
        filas.update { lista ->
            lista.map {
                if (it.id == id && it.ownerUid == uid && it.actualizadoEn == version) {
                    it.copy(
                        intentos = intentos,
                        ultimoError = error,
                        syncStatus = if (marcarError == 1) SyncStatus.ERROR else it.syncStatus
                    )
                } else it
            }
        }
        return 1
    }

    override suspend fun reintentarConError(uid: String): Int {
        filas.update { lista ->
            lista.map {
                if (it.ownerUid == uid && it.syncStatus == SyncStatus.ERROR)
                    it.copy(syncStatus = SyncStatus.PENDING, intentos = 0, ultimoError = null)
                else it
            }
        }
        return 1
    }

    override suspend fun eliminarSincronizados(uid: String): Int {
        filas.update { lista -> lista.filter { !(it.ownerUid == uid && it.syncStatus == SyncStatus.SYNCED) } }
        return 1
    }
}

/** Preferencias en memoria. */
class PreferenciasFalsas(inicial: PreferenciasUsuario = PreferenciasUsuario()) : PreferenciasRepository {
    private val estado = MutableStateFlow(inicial)
    override val preferencias: Flow<PreferenciasUsuario> = estado
    override suspend fun cambiarTema(tema: TemaApp) = estado.update { it.copy(tema = tema) }
    override suspend fun cambiarMostrarCompletados(mostrar: Boolean) = estado.update { it.copy(mostrarCompletados = mostrar) }
    override suspend fun cambiarOrden(orden: OrdenListado) = estado.update { it.copy(orden = orden) }
    override suspend fun cambiarFiltroPrioridad(filtro: FiltroPrioridad) = estado.update { it.copy(filtroPrioridad = filtro) }
}

/**
 * Servicio remoto de prueba que se comporta como Firestore con las reglas de seguridad aplicadas:
 * guarda por cuenta y por clientId (set = upsert idempotente) y rechaza con 403 cualquier acceso
 * a una cuenta distinta de [uidAutenticado].
 */
class FuenteRemotaFalsa(var uidAutenticado: String? = null) : FuenteRemota {
    private val datos = mutableMapOf<String, MutableMap<String, RecordatorioDto>>()

    /** Si no es null, toda operación devuelve este fallo (sin conexión, 500, timeout, etc.). */
    var fallo: ResultadoRemoto<Nothing>? = null
    var retardoMs: Long = 0L

    /** Se ejecuta después de que el servicio guardó (simula cambios del usuario durante el envío). */
    var durante: (suspend () -> Unit)? = null

    var escrituras = 0

    fun documentos(uid: String): List<RecordatorioDto> = datos[uid]?.values?.toList().orEmpty()

    /** Simula que otro dispositivo de la cuenta escribe directamente en el servicio. */
    fun escribirDesdeOtroDispositivo(uid: String, dto: RecordatorioDto) {
        datos.getOrPut(uid) { mutableMapOf() }[dto.clientId] = dto
    }

    private fun denegado(uid: String): ResultadoRemoto<Nothing>? = when {
        uidAutenticado == null -> ResultadoRemoto.SolicitudInvalida(401, "sin sesión")
        uid != uidAutenticado -> ResultadoRemoto.SolicitudInvalida(403, "reglas de seguridad")
        else -> null
    }

    private suspend fun previo(uid: String): ResultadoRemoto<Nothing>? {
        if (retardoMs > 0) delay(retardoMs)
        return fallo ?: denegado(uid)
    }

    override suspend fun listar(uid: String): ResultadoRemoto<List<RecordatorioDto>> {
        previo(uid)?.let { return it }
        return ResultadoRemoto.Exito(documentos(uid))
    }

    override suspend fun guardar(uid: String, recordatorio: RecordatorioDto): ResultadoRemoto<Unit> {
        previo(uid)?.let { return it }
        datos.getOrPut(uid) { mutableMapOf() }[recordatorio.clientId] = recordatorio
        escrituras++
        durante?.invoke()
        return ResultadoRemoto.Exito(Unit)
    }

    override suspend fun eliminar(uid: String, clientId: String): ResultadoRemoto<Unit> {
        previo(uid)?.let { return it }
        datos[uid]?.remove(clientId) // borrar algo que no existe es una operación válida e idempotente
        return ResultadoRemoto.Exito(Unit)
    }

    override suspend fun probarAccesoAjeno(uidAjeno: String): ResultadoRemoto<Int> {
        previo(uidAjeno)?.let { return it }
        return ResultadoRemoto.Exito(documentos(uidAjeno).size)
    }
}

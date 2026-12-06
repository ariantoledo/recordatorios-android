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
import com.teclab.recordatorios.data.remote.RecordatorioDto
import com.teclab.recordatorios.data.remote.RecordatoriosApi
import com.teclab.recordatorios.data.remote.ServidorSimulado
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response
import java.io.IOException

/** DAO en memoria que reproduce el comportamiento de las consultas de Room. */
class DaoFalso : RecordatorioDao {
    private val filas = MutableStateFlow<List<RecordatorioEntity>>(emptyList())
    private var siguienteId = 1

    val actuales: List<RecordatorioEntity> get() = filas.value

    private fun visibles(lista: List<RecordatorioEntity>) = lista
        .filter { it.syncStatus != SyncStatus.PENDING_DELETE }
        .sortedWith(compareByDescending<RecordatorioEntity> { it.actualizadoEn }.thenByDescending { it.id })

    override fun observarTodos(): Flow<List<RecordatorioEntity>> = filas.map { visibles(it) }

    override fun observarFiltrado(ocultarCompletados: Int, prioridad: Int): Flow<List<RecordatorioEntity>> =
        observarTodos().map { lista ->
            lista.filter {
                (ocultarCompletados == 0 || it.estado != EstadoDb.COMPLETADO) &&
                    (prioridad == 0 || it.prioridad == prioridad)
            }
        }

    override fun observarPorCategoria(categoriaId: String): Flow<List<RecordatorioEntity>> =
        observarTodos().map { lista -> lista.filter { it.categoriaId == categoriaId } }

    override fun observarPorId(id: Int): Flow<RecordatorioEntity?> =
        filas.map { lista -> lista.firstOrNull { it.id == id && it.syncStatus != SyncStatus.PENDING_DELETE } }

    override fun contarPendientes(): Flow<Int> = filas.map { lista ->
        lista.count { it.syncStatus == SyncStatus.PENDING || it.syncStatus == SyncStatus.PENDING_DELETE }
    }

    override fun contarConError(): Flow<Int> = filas.map { lista -> lista.count { it.syncStatus == SyncStatus.ERROR } }

    override suspend fun obtenerPorId(id: Int): RecordatorioEntity? = filas.value.firstOrNull { it.id == id }

    override suspend fun obtenerPorClientId(clientId: String): RecordatorioEntity? =
        filas.value.firstOrNull { it.clientId == clientId }

    override suspend fun obtenerPorRemoteId(remoteId: Long): RecordatorioEntity? =
        filas.value.firstOrNull { it.remoteId == remoteId }

    override suspend fun obtenerPendientes(): List<RecordatorioEntity> = filas.value
        .filter { it.syncStatus == SyncStatus.PENDING || it.syncStatus == SyncStatus.PENDING_DELETE }
        .sortedWith(compareBy<RecordatorioEntity> { it.actualizadoEn }.thenBy { it.id })

    override suspend fun obtenerSincronizados(): List<RecordatorioEntity> =
        filas.value.filter { it.syncStatus == SyncStatus.SYNCED && it.remoteId != null }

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

    override suspend fun eliminarPorId(id: Int): Int {
        filas.update { lista -> lista.filter { it.id != id } }
        return 1
    }

    override suspend fun marcarParaEliminar(id: Int, ahora: Long): Int {
        filas.update { lista ->
            lista.map {
                if (it.id == id) it.copy(syncStatus = SyncStatus.PENDING_DELETE, actualizadoEn = ahora, intentos = 0, ultimoError = null)
                else it
            }
        }
        return 1
    }

    override suspend fun marcarTodosParaEliminar(ahora: Long): Int {
        filas.update { lista ->
            lista.map {
                if (it.syncStatus != SyncStatus.PENDING_DELETE) {
                    it.copy(syncStatus = SyncStatus.PENDING_DELETE, actualizadoEn = ahora, intentos = 0, ultimoError = null)
                } else it
            }
        }
        return 1
    }

    override suspend fun marcarSincronizado(id: Int, remoteId: Long, version: Long): Int {
        filas.update { lista ->
            lista.map {
                if (it.id != id) it else it.copy(
                    remoteId = remoteId,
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

    override suspend fun registrarFallo(id: Int, intentos: Int, error: String, marcarError: Int, version: Long): Int {
        filas.update { lista ->
            lista.map {
                if (it.id == id && it.actualizadoEn == version) {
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

    override suspend fun reintentarConError(): Int {
        filas.update { lista ->
            lista.map {
                if (it.syncStatus == SyncStatus.ERROR) it.copy(syncStatus = SyncStatus.PENDING, intentos = 0, ultimoError = null)
                else it
            }
        }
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
 * API de prueba respaldada por el servidor simulado real (con su idempotencia por clientId) y
 * con interruptores para provocar excepciones de red o códigos HTTP de error.
 */
class ApiFalsa(val servidor: ServidorSimulado = ServidorSimulado(archivo = null, latenciaMs = 0L, sembrar = false)) : RecordatoriosApi {
    var excepcion: IOException? = null
    var codigoHttp: Int? = null
    var retardoMs: Long = 0L

    /** Se ejecuta después de que el servidor procesó una creación (simula cambios del usuario durante el envío). */
    var durante: (suspend () -> Unit)? = null

    var llamadasCrear = 0

    private suspend fun <T> conFallos(bloque: () -> Response<T>): Response<T> {
        if (retardoMs > 0) delay(retardoMs)
        excepcion?.let { throw it }
        codigoHttp?.let {
            return Response.error(it, """{"error":"simulado"}""".toResponseBody("application/json".toMediaType()))
        }
        return bloque()
    }

    override suspend fun listar(): Response<List<RecordatorioDto>> = conFallos { Response.success(servidor.listar()) }

    override suspend fun crear(recordatorio: RecordatorioDto): Response<RecordatorioDto> {
        llamadasCrear++
        val respuesta = conFallos { Response.success(201, servidor.crear(recordatorio).first) }
        if (respuesta.isSuccessful) durante?.invoke()
        return respuesta
    }

    override suspend fun actualizar(id: Long, recordatorio: RecordatorioDto): Response<RecordatorioDto> =
        conFallos {
            val actualizado = servidor.actualizar(id, recordatorio)
            if (actualizado != null) Response.success(actualizado)
            else Response.error(404, """{"error":"no existe"}""".toResponseBody("application/json".toMediaType()))
        }

    override suspend fun eliminar(id: Long): Response<Unit> = conFallos {
        if (servidor.eliminar(id)) Response.success(Unit)
        else Response.error(404, """{"error":"no existe"}""".toResponseBody("application/json".toMediaType()))
    }

    override suspend fun eliminarPorClientId(clientId: String): Response<Unit> = conFallos {
        if (servidor.eliminarPorClientId(clientId)) Response.success(Unit)
        else Response.error(404, """{"error":"no existe"}""".toResponseBody("application/json".toMediaType()))
    }
}

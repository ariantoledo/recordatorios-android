package com.teclab.recordatorios.data.remote

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.google.firebase.firestore.Source
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * Implementación con Cloud Firestore. Estructura de los datos:
 *
 *     {raiz}/{uid}/reminders/{clientId}      (raiz = "users" en prod, "users_dev" en dev)
 *
 * Las reglas de seguridad del servidor (firestore.rules) solo permiten leer y escribir en el
 * documento de la cuenta autenticada: la app no confía en ocultar botones para proteger los datos.
 *
 * Detalle importante: la caché propia de Firestore se desactiva (ver ContenedorApp). La
 * persistencia local la maneja Room; así no hay dos bases locales y los fallos de red se
 * informan de inmediato en lugar de quedar encolados dentro del SDK.
 */
class FuenteRemotaFirestore(
    private val firestore: FirebaseFirestore,
    private val raiz: String,
    private val tiempoLimiteMs: Long = TIEMPO_LIMITE_MS,
    private val hayConexion: () -> Boolean = { true }
) : FuenteRemota {

    private fun coleccion(uid: String) = firestore.collection(raiz).document(uid).collection(SUBCOLECCION)

    override suspend fun listar(uid: String): ResultadoRemoto<List<RecordatorioDto>> =
        ejecutar {
            // Source.SERVER: si no hay red falla enseguida en lugar de devolver datos viejos de caché.
            val resultado = coleccion(uid).get(Source.SERVER).await()
            resultado.documents.mapNotNull { it.data?.aRecordatorioDto(it.id) }
        }

    override suspend fun guardar(uid: String, recordatorio: RecordatorioDto): ResultadoRemoto<Unit> =
        ejecutar {
            // set() sobre el documento con id = clientId: crea o reemplaza el MISMO documento.
            coleccion(uid).document(recordatorio.clientId).set(recordatorio.aMapa()).await()
            Unit
        }

    override suspend fun eliminar(uid: String, clientId: String): ResultadoRemoto<Unit> =
        ejecutar {
            coleccion(uid).document(clientId).delete().await()
            Unit
        }

    override suspend fun probarAccesoAjeno(uidAjeno: String): ResultadoRemoto<Int> =
        ejecutar { coleccion(uidAjeno).get(Source.SERVER).await().size() }

    private suspend fun <T> ejecutar(operacion: suspend () -> T): ResultadoRemoto<T> {
        // Sin red no se espera al tiempo límite: se informa enseguida y el registro sigue pendiente.
        if (!hayConexion()) return ResultadoRemoto.SinConexion
        return try {
            ResultadoRemoto.Exito(withTimeout(tiempoLimiteMs) { operacion() })
        } catch (e: TimeoutCancellationException) {
            ResultadoRemoto.Timeout
        } catch (e: FirebaseFirestoreException) {
            clasificarCodigoFirestore(e.code, e.message)
        } catch (e: java.io.IOException) {
            ResultadoRemoto.SinConexion
        }
    }

    companion object {
        const val SUBCOLECCION = "reminders"
        const val TIEMPO_LIMITE_MS = 10_000L
    }
}

/** Traduce los códigos de error de Firestore a los resultados que entiende el repositorio. */
fun clasificarCodigoFirestore(codigo: Code, mensaje: String?): ResultadoRemoto<Nothing> = when (codigo) {
    Code.UNAVAILABLE -> ResultadoRemoto.SinConexion
    Code.DEADLINE_EXCEEDED -> ResultadoRemoto.Timeout
    Code.PERMISSION_DENIED -> ResultadoRemoto.SolicitudInvalida(403, mensaje)
    Code.UNAUTHENTICATED -> ResultadoRemoto.SolicitudInvalida(401, mensaje)
    Code.INVALID_ARGUMENT, Code.FAILED_PRECONDITION, Code.OUT_OF_RANGE, Code.NOT_FOUND ->
        ResultadoRemoto.SolicitudInvalida(400, mensaje)
    Code.RESOURCE_EXHAUSTED -> ResultadoRemoto.ErrorServidor(429)
    else -> ResultadoRemoto.ErrorServidor(500)
}

// ---------- Mapeo DTO <-> documento de Firestore (explícito, sin reflexión) ----------

fun RecordatorioDto.aMapa(): Map<String, Any?> = mapOf(
    "clientId" to clientId,
    "titulo" to titulo,
    "descripcion" to descripcion,
    "categoria" to categoria,
    "prioridad" to prioridad,
    "estado" to estado,
    "fechaLimite" to fechaLimite,
    "postergadoHasta" to postergadoHasta,
    "ubicacion" to ubicacion?.let {
        mapOf("nombre" to it.nombre, "latitud" to it.latitud, "longitud" to it.longitud)
    },
    "actualizadoEn" to actualizadoEn
)

/** Lee un documento remoto; devuelve null si le faltan datos obligatorios (se ignora, no rompe). */
fun Map<String, Any?>.aRecordatorioDto(idDocumento: String): RecordatorioDto? {
    val titulo = this["titulo"] as? String ?: return null
    val categoria = this["categoria"] as? String ?: return null
    val prioridad = this["prioridad"] as? String ?: return null
    val estado = this["estado"] as? String ?: return null
    val actualizadoEn = (this["actualizadoEn"] as? Number)?.toLong() ?: return null
    val ubicacion = (this["ubicacion"] as? Map<*, *>)?.let { mapa ->
        val nombre = mapa["nombre"] as? String
        val latitud = (mapa["latitud"] as? Number)?.toDouble()
        val longitud = (mapa["longitud"] as? Number)?.toDouble()
        if (nombre != null && latitud != null && longitud != null) UbicacionDto(nombre, latitud, longitud) else null
    }
    return RecordatorioDto(
        clientId = idDocumento, // el id del documento es la identidad estable
        titulo = titulo,
        descripcion = this["descripcion"] as? String,
        categoria = categoria,
        prioridad = prioridad,
        estado = estado,
        fechaLimite = this["fechaLimite"] as? String,
        postergadoHasta = this["postergadoHasta"] as? String,
        ubicacion = ubicacion,
        actualizadoEn = actualizadoEn
    )
}

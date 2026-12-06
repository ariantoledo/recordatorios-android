package com.teclab.recordatorios.data.remote

import kotlinx.serialization.SerializationException
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * Resultado de una llamada al servicio ya interpretado. Toda la lógica de códigos HTTP y
 * excepciones de red vive en la capa de datos: las pantallas solo reciben estados recuperables.
 */
sealed interface ResultadoRemoto<out T> {
    data class Exito<T>(val dato: T) : ResultadoRemoto<T>

    /** No hay conexión (sin red, DNS o servidor inalcanzable). */
    data object SinConexion : ResultadoRemoto<Nothing>

    /** El servicio no respondió a tiempo. */
    data object Timeout : ResultadoRemoto<Nothing>

    /** Error 5xx (o 429): el problema es del servidor y puede resolverse luego. */
    data class ErrorServidor(val codigo: Int) : ResultadoRemoto<Nothing>

    /** Error 4xx: la solicitud fue rechazada; reenviarla igual no sirve. */
    data class SolicitudInvalida(val codigo: Int, val mensaje: String?) : ResultadoRemoto<Nothing>

    /** Respuesta exitosa pero con contenido ilegible o incompleto. */
    data object RespuestaInvalida : ResultadoRemoto<Nothing>
}

/** Los errores de conectividad, timeout y servidor se reintentan más tarde; los demás, no. */
val ResultadoRemoto<*>.esReintentable: Boolean
    get() = this is ResultadoRemoto.SinConexion ||
        this is ResultadoRemoto.Timeout ||
        this is ResultadoRemoto.ErrorServidor

/** Llamada que devuelve cuerpo (se exige que exista). */
suspend fun <T : Any> llamarServicio(llamada: suspend () -> Response<T>): ResultadoRemoto<T> =
    ejecutarLlamada<T, T>(llamada) { respuesta ->
        val cuerpo = respuesta.body()
        if (cuerpo != null) ResultadoRemoto.Exito(cuerpo) else ResultadoRemoto.RespuestaInvalida
    }

/** Llamada sin cuerpo de respuesta (por ejemplo, DELETE con 204). */
suspend fun llamarServicioSinCuerpo(llamada: suspend () -> Response<Unit>): ResultadoRemoto<Unit> =
    ejecutarLlamada<Unit, Unit>(llamada) { ResultadoRemoto.Exito(Unit) }

private suspend fun <T, R> ejecutarLlamada(
    llamada: suspend () -> Response<T>,
    extraer: (Response<T>) -> ResultadoRemoto<R>
): ResultadoRemoto<R> =
    try {
        val respuesta = llamada()
        if (respuesta.isSuccessful) {
            extraer(respuesta)
        } else {
            clasificarCodigoHttp(respuesta.code(), respuesta.errorBody()?.string())
        }
    } catch (e: SocketTimeoutException) {
        ResultadoRemoto.Timeout
    } catch (e: IOException) {
        ResultadoRemoto.SinConexion
    } catch (e: SerializationException) {
        ResultadoRemoto.RespuestaInvalida
    }

fun clasificarCodigoHttp(codigo: Int, mensaje: String?): ResultadoRemoto<Nothing> = when (codigo) {
    408 -> ResultadoRemoto.Timeout
    429 -> ResultadoRemoto.ErrorServidor(codigo)
    in 500..599 -> ResultadoRemoto.ErrorServidor(codigo)
    else -> ResultadoRemoto.SolicitudInvalida(codigo, mensaje)
}

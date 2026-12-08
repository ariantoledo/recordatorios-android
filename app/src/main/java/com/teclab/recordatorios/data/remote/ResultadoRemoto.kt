package com.teclab.recordatorios.data.remote

/**
 * Resultado de una operación contra el servicio remoto, ya interpretado. Todo el conocimiento del
 * proveedor (códigos y excepciones de Firebase) vive en la capa de datos: las pantallas solo
 * reciben estados recuperables y nunca ven una excepción del proveedor.
 */
sealed interface ResultadoRemoto<out T> {
    data class Exito<T>(val dato: T) : ResultadoRemoto<T>

    /** No hay conexión (sin red o servicio inalcanzable). */
    data object SinConexion : ResultadoRemoto<Nothing>

    /** El servicio no respondió a tiempo. */
    data object Timeout : ResultadoRemoto<Nothing>

    /** Falla del lado del servicio (no disponible, saturado, error interno): puede resolverse luego. */
    data class ErrorServidor(val codigo: Int) : ResultadoRemoto<Nothing>

    /**
     * El servicio rechazó la solicitud: reenviarla igual no sirve. Incluye 401 (sesión inválida),
     * 403 (reglas de seguridad: acceso denegado) y datos que no cumplen las reglas.
     */
    data class SolicitudInvalida(val codigo: Int, val mensaje: String?) : ResultadoRemoto<Nothing>

    /** Respuesta exitosa pero con contenido ilegible o incompleto. */
    data object RespuestaInvalida : ResultadoRemoto<Nothing>
}

/** Los errores de conectividad, timeout y servidor se reintentan más tarde; los demás, no. */
val ResultadoRemoto<*>.esReintentable: Boolean
    get() = this is ResultadoRemoto.SinConexion ||
        this is ResultadoRemoto.Timeout ||
        this is ResultadoRemoto.ErrorServidor

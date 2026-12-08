package com.teclab.recordatorios.data.auth

import kotlinx.coroutines.flow.StateFlow

/** Estado de la sesión, tal como lo entiende la aplicación (sin tipos del proveedor). */
sealed interface EstadoSesion {
    /** Todavía se está comprobando si hay una sesión guardada (apertura de la app). */
    data object Verificando : EstadoSesion

    /**
     * No hay sesión. [sesionInvalida] es true cuando había una y dejó de ser válida
     * (cuenta eliminada o deshabilitada, o token revocado).
     */
    data class SinSesion(val sesionInvalida: Boolean = false) : EstadoSesion

    data class Activa(val uid: String, val email: String?) : EstadoSesion
}

/** Resultado de registrarse o iniciar sesión; los errores del proveedor se traducen a estos casos. */
sealed interface ResultadoAuth {
    data object Exito : ResultadoAuth
    data object CredencialesInvalidas : ResultadoAuth
    data object CuentaInexistente : ResultadoAuth
    data object EmailEnUso : ResultadoAuth
    data object ContrasenaDebil : ResultadoAuth
    data object SinConexion : ResultadoAuth
    data object DemasiadosIntentos : ResultadoAuth
    data object Otro : ResultadoAuth
}

/**
 * Autenticación de la app. Autenticar es comprobar QUIÉN es la persona; qué puede leer o escribir
 * (autorización) lo decide el servicio con las reglas de Firestore. La app no guarda contraseñas ni
 * tokens: de la sesión se ocupa el SDK del proveedor.
 */
interface AuthRepository {

    val estado: StateFlow<EstadoSesion>

    suspend fun registrar(email: String, contrasena: String): ResultadoAuth

    suspend fun iniciarSesion(email: String, contrasena: String): ResultadoAuth

    fun cerrarSesion()

    /**
     * Comprueba contra el servidor que la sesión guardada siga siendo válida. Si no lo es, cierra la
     * sesión y el estado pasa a SinSesion(sesionInvalida = true). Sin conexión conserva la sesión.
     */
    suspend fun verificarSesion()
}

/** Validación local de los datos del formulario, antes de enviarlos al servicio. */
object ValidacionCredenciales {
    private val formatoEmail = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    const val LARGO_MINIMO_CONTRASENA = 6

    fun errorEmail(email: String): String? = when {
        email.isBlank() -> "Ingresá tu correo."
        !formatoEmail.matches(email.trim()) -> "El correo no tiene un formato válido."
        else -> null
    }

    fun errorContrasena(contrasena: String): String? = when {
        contrasena.isEmpty() -> "Ingresá tu contraseña."
        contrasena.length < LARGO_MINIMO_CONTRASENA ->
            "La contraseña debe tener al menos $LARGO_MINIMO_CONTRASENA caracteres."
        else -> null
    }
}

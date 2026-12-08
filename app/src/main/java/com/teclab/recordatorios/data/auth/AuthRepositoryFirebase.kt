package com.teclab.recordatorios.data.auth

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/**
 * Implementación con Firebase Authentication (correo y contraseña).
 *
 * La contraseña se envía al servicio y no se guarda en ningún lado. El token de sesión lo
 * administra el SDK en el almacenamiento privado de la app: no se duplica en DataStore ni en Room.
 */
class AuthRepositoryFirebase(private val auth: FirebaseAuth) : AuthRepository {

    /** Distingue "la persona cerró sesión" de "la sesión desapareció" (cuenta eliminada, token revocado). */
    @Volatile
    private var cierreVoluntario = false

    private val _estado = MutableStateFlow<EstadoSesion>(EstadoSesion.Verificando)
    override val estado: StateFlow<EstadoSesion> = _estado.asStateFlow()

    init {
        // Se dispara al registrar el listener (con la sesión guardada, si existe) y en cada cambio.
        auth.addAuthStateListener { firebaseAuth ->
            val usuario = firebaseAuth.currentUser
            _estado.value = if (usuario != null) {
                EstadoSesion.Activa(uid = usuario.uid, email = usuario.email)
            } else {
                val habiaSesion = _estado.value is EstadoSesion.Activa
                // Si había una sesión activa y desapareció sin que la persona la cerrara, no es válida.
                EstadoSesion.SinSesion(sesionInvalida = habiaSesion && !cierreVoluntario)
            }
            cierreVoluntario = false
        }
    }

    override suspend fun registrar(email: String, contrasena: String): ResultadoAuth =
        ejecutar { auth.createUserWithEmailAndPassword(email.trim(), contrasena).await() }

    override suspend fun iniciarSesion(email: String, contrasena: String): ResultadoAuth =
        ejecutar { auth.signInWithEmailAndPassword(email.trim(), contrasena).await() }

    override fun cerrarSesion() {
        cierreVoluntario = true
        auth.signOut()
    }

    override suspend fun verificarSesion() {
        val usuario: FirebaseUser = auth.currentUser ?: return
        try {
            // reload() consulta al servidor: falla si la cuenta fue eliminada o deshabilitada.
            usuario.reload().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidUserException) {
            auth.signOut() // el listener deja SinSesion(sesionInvalida = true)
        } catch (e: FirebaseAuthException) {
            // Token revocado u otro motivo de autenticación: la sesión ya no sirve.
            auth.signOut()
        } catch (e: Exception) {
            // Sin conexión u otro fallo transitorio: se conserva la sesión (la app sigue en modo local).
        }
    }

    private suspend fun ejecutar(operacion: suspend () -> Unit): ResultadoAuth =
        try {
            operacion()
            ResultadoAuth.Exito
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthWeakPasswordException) {
            ResultadoAuth.ContrasenaDebil
        } catch (e: FirebaseAuthUserCollisionException) {
            ResultadoAuth.EmailEnUso
        } catch (e: FirebaseAuthInvalidUserException) {
            ResultadoAuth.CuentaInexistente
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            ResultadoAuth.CredencialesInvalidas
        } catch (e: FirebaseTooManyRequestsException) {
            ResultadoAuth.DemasiadosIntentos
        } catch (e: FirebaseNetworkException) {
            ResultadoAuth.SinConexion
        } catch (e: Exception) {
            ResultadoAuth.Otro
        }
}

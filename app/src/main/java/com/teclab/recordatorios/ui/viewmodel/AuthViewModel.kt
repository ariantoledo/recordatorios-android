package com.teclab.recordatorios.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teclab.recordatorios.data.auth.AuthRepository
import com.teclab.recordatorios.data.auth.ResultadoAuth
import com.teclab.recordatorios.data.auth.ValidacionCredenciales
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Estado de la pantalla de acceso: formulario, progreso y error, sin detalles del proveedor. */
data class AuthUiState(
    val email: String = "",
    val contrasena: String = "",
    val modoRegistro: Boolean = false,
    val enProgreso: Boolean = false,
    val errorEmail: String? = null,
    val errorContrasena: String? = null,
    /** Error general del intento (credenciales, red, etc.) ya traducido a texto para la persona. */
    val errorGeneral: String? = null,
    /** La sesión guardada dejó de ser válida: se avisa en la pantalla de acceso. */
    val sesionInvalida: Boolean = false
)

class AuthViewModel(
    private val autenticacion: AuthRepository,
    sesionInvalida: Boolean
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState(sesionInvalida = sesionInvalida))
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun onEmailChange(valor: String) = _uiState.update {
        it.copy(email = valor, errorEmail = null, errorGeneral = null)
    }

    fun onContrasenaChange(valor: String) = _uiState.update {
        it.copy(contrasena = valor, errorContrasena = null, errorGeneral = null)
    }

    fun onAlternarModo() = _uiState.update {
        it.copy(
            modoRegistro = !it.modoRegistro,
            errorEmail = null,
            errorContrasena = null,
            errorGeneral = null
        )
    }

    fun onEnviar() {
        val actual = _uiState.value
        if (actual.enProgreso) return

        val errorEmail = ValidacionCredenciales.errorEmail(actual.email)
        val errorContrasena = ValidacionCredenciales.errorContrasena(actual.contrasena)
        if (errorEmail != null || errorContrasena != null) {
            _uiState.update { it.copy(errorEmail = errorEmail, errorContrasena = errorContrasena) }
            return
        }

        _uiState.update { it.copy(enProgreso = true, errorGeneral = null, sesionInvalida = false) }
        viewModelScope.launch {
            val email = actual.email.trim()
            val resultado = if (actual.modoRegistro) {
                autenticacion.registrar(email, actual.contrasena)
            } else {
                autenticacion.iniciarSesion(email, actual.contrasena)
            }
            // Si sale bien, el estado de sesión cambia y MainActivity muestra la app: no hay que navegar aquí.
            _uiState.update {
                it.copy(
                    enProgreso = false,
                    contrasena = if (resultado == ResultadoAuth.Exito) "" else it.contrasena,
                    errorGeneral = textoError(resultado)
                )
            }
        }
    }

    private fun textoError(resultado: ResultadoAuth): String? = when (resultado) {
        ResultadoAuth.Exito -> null
        ResultadoAuth.CredencialesInvalidas -> "El correo o la contraseña no son correctos."
        ResultadoAuth.CuentaInexistente -> "No existe una cuenta con ese correo. Podés crearla."
        ResultadoAuth.EmailEnUso -> "Ya hay una cuenta con ese correo. Probá iniciar sesión."
        ResultadoAuth.ContrasenaDebil -> "La contraseña es muy débil. Usá al menos 6 caracteres."
        ResultadoAuth.SinConexion -> "No hay conexión. Revisá tu internet e intentá de nuevo."
        ResultadoAuth.DemasiadosIntentos -> "Demasiados intentos. Esperá un momento e intentá de nuevo."
        ResultadoAuth.Otro -> "No se pudo completar la operación. Intentá de nuevo."
    }
}

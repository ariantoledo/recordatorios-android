package com.teclab.recordatorios

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.teclab.recordatorios.data.auth.EstadoSesion
import com.teclab.recordatorios.ui.PantallaAuth
import com.teclab.recordatorios.ui.PantallaVerificandoSesion
import com.teclab.recordatorios.ui.viewmodel.AuthViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teclab.recordatorios.data.prefs.PreferenciasUsuario
import com.teclab.recordatorios.data.prefs.TemaApp
import com.teclab.recordatorios.navigation.AppNavHost
import com.teclab.recordatorios.ui.theme.RecordatoriosTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val contenedor = (application as RecordatoriosApp).contenedor
        setContent {
            // El tema sale de las preferencias guardadas en DataStore.
            val preferencias by contenedor.preferencias.preferencias
                .collectAsStateWithLifecycle(initialValue = PreferenciasUsuario())
            val oscuro = when (preferencias.tema) {
                TemaApp.SISTEMA -> isSystemInDarkTheme()
                TemaApp.CLARO -> false
                TemaApp.OSCURO -> true
            }
            RecordatoriosTheme(darkTheme = oscuro) {
                val sesion by contenedor.autenticacion.estado.collectAsStateWithLifecycle()
                when (val s = sesion) {
                    EstadoSesion.Verificando -> PantallaVerificandoSesion()
                    is EstadoSesion.SinSesion -> {
                        // Una sola pantalla de acceso por episodio; el ViewModel recuerda lo escrito.
                        val viewModel: AuthViewModel = viewModel(
                            factory = viewModelFactory {
                                initializer { AuthViewModel(contenedor.autenticacion, s.sesionInvalida) }
                            }
                        )
                        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                        PantallaAuth(
                            uiState = uiState,
                            onEmailChange = viewModel::onEmailChange,
                            onContrasenaChange = viewModel::onContrasenaChange,
                            onAlternarModo = viewModel::onAlternarModo,
                            onEnviar = viewModel::onEnviar
                        )
                    }
                    // key(uid): al cambiar de cuenta se descarta toda la navegación y los ViewModels.
                    is EstadoSesion.Activa -> key(s.uid) {
                        AppNavHost(
                            repositorio = contenedor.repositorio,
                            simulador = contenedor.repositorio,
                            preferencias = contenedor.preferencias,
                            autenticacion = contenedor.autenticacion,
                            controlRed = contenedor.controlRed,
                            cerrarSesion = contenedor::cerrarSesion
                        )
                    }
                }
            }
        }
    }
}

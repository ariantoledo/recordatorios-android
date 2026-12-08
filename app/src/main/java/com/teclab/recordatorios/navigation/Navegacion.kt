package com.teclab.recordatorios.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.teclab.recordatorios.data.ControlSimulacion
import com.teclab.recordatorios.BuildConfig
import com.teclab.recordatorios.data.RecordatoriosRepository
import com.teclab.recordatorios.data.auth.AuthRepository
import com.teclab.recordatorios.data.prefs.PreferenciasRepository
import com.teclab.recordatorios.data.remote.ControlRed
import com.teclab.recordatorios.ui.PantallaAjustes
import com.teclab.recordatorios.ui.PantallaCrear
import com.teclab.recordatorios.ui.PantallaDetalle
import com.teclab.recordatorios.ui.PantallaListado
import com.teclab.recordatorios.ui.viewmodel.AjustesViewModel
import com.teclab.recordatorios.ui.viewmodel.CrearViewModel
import com.teclab.recordatorios.ui.viewmodel.DetalleUiState
import com.teclab.recordatorios.ui.viewmodel.DetalleViewModel
import com.teclab.recordatorios.ui.viewmodel.ListaViewModel
import kotlinx.serialization.Serializable

// ----- Rutas tipadas -----

/** Destino inicial, sin argumentos. */
@Serializable
object ListaRoute

/** Formulario de creación, sin argumentos. */
@Serializable
object CrearRoute

/** Detalle: transporta únicamente el identificador del recordatorio. */
@Serializable
data class DetalleRoute(val id: Int)

/** Preferencias (DataStore) y controles de sincronización, sin argumentos. */
@Serializable
object AjustesRoute

/**
 * Grafo de navegación. Es el único lugar que conoce el NavController: las pantallas
 * comunican sus acciones mediante lambdas y no saben a dónde se navega.
 */
@Composable
fun AppNavHost(
    repositorio: RecordatoriosRepository,
    simulador: ControlSimulacion,
    preferencias: PreferenciasRepository,
    autenticacion: AuthRepository,
    controlRed: ControlRed?,
    cerrarSesion: suspend () -> Unit,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController()
) {
    NavHost(
        navController = navController,
        startDestination = ListaRoute,
        modifier = modifier
    ) {
        composable<ListaRoute> {
            val viewModel: ListaViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { ListaViewModel(repositorio, simulador) }
                }
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val estadoSync by viewModel.estadoSync.collectAsStateWithLifecycle()

            PantallaListado(
                uiState = uiState,
                estadoSync = estadoSync,
                onCrearRecordatorio = { navController.navigate(CrearRoute) },
                onRecordatorioClick = { id -> navController.navigate(DetalleRoute(id)) },
                onReintentar = viewModel::onReintentar,
                onSincronizar = viewModel::onSincronizar,
                onAbrirAjustes = { navController.navigate(AjustesRoute) },
                onSimularDatos = viewModel::onSimularDatos,
                onSimularVacio = viewModel::onSimularVacio,
                onSimularErrorCarga = viewModel::onSimularErrorCarga,
                onSimularErrorGuardado = viewModel::onSimularErrorGuardado,
                mostrarSimulacion = BuildConfig.HERRAMIENTAS_PRUEBA
            )
        }

        composable<CrearRoute> {
            val viewModel: CrearViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { CrearViewModel(repositorio) }
                }
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            // Al guardar con éxito se regresa al listado que ya está en la pila (sin agregar otra copia).
            LaunchedEffect(uiState.guardado) {
                if (uiState.guardado) navController.popBackStack()
            }

            PantallaCrear(
                uiState = uiState,
                onTituloChange = viewModel::onTituloChange,
                onDescripcionChange = viewModel::onDescripcionChange,
                onCategoriaChange = viewModel::onCategoriaChange,
                onPrioridadChange = viewModel::onPrioridadChange,
                onCampoTocado = viewModel::onCampoTocado,
                onGuardar = viewModel::onGuardar,
                onCancelar = { navController.popBackStack() }
            )
        }

        composable<DetalleRoute> { entrada ->
            val ruta = entrada.toRoute<DetalleRoute>()
            val viewModel: DetalleViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { DetalleViewModel(repositorio, ruta.id) }
                }
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            // Después de eliminar se vuelve al listado que ya está en la pila.
            LaunchedEffect(uiState) {
                if (uiState is DetalleUiState.Eliminado) navController.popBackStack()
            }

            PantallaDetalle(
                uiState = uiState,
                onVolver = { navController.popBackStack() },
                onReintentar = viewModel::onReintentar,
                onAlternarCompletado = viewModel::onAlternarCompletado,
                onEliminar = viewModel::onEliminar
            )
        }

        composable<AjustesRoute> {
            val viewModel: AjustesViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        AjustesViewModel(
                            preferencias, repositorio, autenticacion, controlRed,
                            cerrarSesion, BuildConfig.VERSION_NAME, BuildConfig.HERRAMIENTAS_PRUEBA
                        )
                    }
                }
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            PantallaAjustes(
                uiState = uiState,
                onVolver = { navController.popBackStack() },
                onTemaChange = viewModel::onTemaChange,
                onMostrarCompletadosChange = viewModel::onMostrarCompletadosChange,
                onOrdenChange = viewModel::onOrdenChange,
                onFiltroPrioridadChange = viewModel::onFiltroPrioridadChange,
                onSincronizar = viewModel::onSincronizar,
                onModoRedChange = viewModel::onModoRedChange,
                onCerrarSesion = viewModel::onCerrarSesion,
                onProbarAccesoAjeno = viewModel::onProbarAccesoAjeno
            )
        }
    }
}

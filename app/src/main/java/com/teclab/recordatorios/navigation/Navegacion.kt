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
import com.teclab.recordatorios.data.RecordatoriosRepository
import com.teclab.recordatorios.ui.PantallaCrear
import com.teclab.recordatorios.ui.PantallaDetalle
import com.teclab.recordatorios.ui.PantallaListado
import com.teclab.recordatorios.ui.viewmodel.CrearViewModel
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

/**
 * Grafo de navegación. Es el único lugar que conoce el NavController: las pantallas
 * comunican sus acciones mediante lambdas y no saben a dónde se navega.
 */
@Composable
fun AppNavHost(
    repositorio: RecordatoriosRepository,
    simulador: ControlSimulacion,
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

            PantallaListado(
                uiState = uiState,
                onCrearRecordatorio = { navController.navigate(CrearRoute) },
                onRecordatorioClick = { id -> navController.navigate(DetalleRoute(id)) },
                onReintentar = viewModel::onReintentar,
                onSimularDatos = viewModel::onSimularDatos,
                onSimularVacio = viewModel::onSimularVacio,
                onSimularErrorCarga = viewModel::onSimularErrorCarga,
                onSimularErrorGuardado = viewModel::onSimularErrorGuardado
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

            PantallaDetalle(
                uiState = uiState,
                onVolver = { navController.popBackStack() },
                onReintentar = viewModel::onReintentar
            )
        }
    }
}

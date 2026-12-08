package com.teclab.recordatorios.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.teclab.recordatorios.data.EstadoSincronizacion
import com.teclab.recordatorios.data.recordatoriosSimulados
import com.teclab.recordatorios.ui.components.BannerSincronizacion
import com.teclab.recordatorios.ui.components.PantallaCargando
import com.teclab.recordatorios.ui.components.PantallaError
import com.teclab.recordatorios.ui.components.PantallaVacia
import com.teclab.recordatorios.ui.components.TarjetaRecordatorio
import com.teclab.recordatorios.ui.theme.RecordatoriosTheme
import com.teclab.recordatorios.ui.viewmodel.ListaUiState

/**
 * Pantalla de listado. No conoce el NavController ni el ViewModel: recibe el estado
 * y comunica las acciones mediante lambdas.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaListado(
    uiState: ListaUiState,
    estadoSync: EstadoSincronizacion,
    onCrearRecordatorio: () -> Unit,
    onRecordatorioClick: (Int) -> Unit,
    onReintentar: () -> Unit,
    onSincronizar: () -> Unit,
    onAbrirAjustes: () -> Unit,
    onSimularDatos: () -> Unit,
    onSimularVacio: () -> Unit,
    onSimularErrorCarga: () -> Unit,
    onSimularErrorGuardado: () -> Unit,
    modifier: Modifier = Modifier,
    /** El menú de simulación existe solo en el flavor dev (herramientas de prueba). */
    mostrarSimulacion: Boolean = false
) {
    var menuAbierto by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Mis recordatorios") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                actions = {
                    IconButton(onClick = onSincronizar) {
                        Icon(Icons.Default.Refresh, contentDescription = "Sincronizar ahora")
                    }
                    IconButton(onClick = onAbrirAjustes) {
                        Icon(Icons.Default.Settings, contentDescription = "Ajustes")
                    }
                    if (mostrarSimulacion) Box {
                        IconButton(onClick = { menuAbierto = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Simulación de estados")
                        }
                        DropdownMenu(
                            expanded = menuAbierto,
                            onDismissRequest = { menuAbierto = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Datos de ejemplo") },
                                onClick = { menuAbierto = false; onSimularDatos() }
                            )
                            DropdownMenuItem(
                                text = { Text("Simular lista vacía") },
                                onClick = { menuAbierto = false; onSimularVacio() }
                            )
                            DropdownMenuItem(
                                text = { Text("Simular error de carga") },
                                onClick = { menuAbierto = false; onSimularErrorCarga() }
                            )
                            DropdownMenuItem(
                                text = { Text("Simular error al guardar") },
                                onClick = { menuAbierto = false; onSimularErrorGuardado() }
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onCrearRecordatorio) {
                Icon(Icons.Default.Add, contentDescription = "Crear recordatorio")
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            BannerSincronizacion(estado = estadoSync)
            Box(modifier = Modifier.weight(1f)) {
                // when exhaustivo: es imposible mostrar a la vez carga, contenido y error.
                when (uiState) {
                    is ListaUiState.Cargando -> PantallaCargando(
                        mensaje = "Cargando recordatorios…"
                    )

                    is ListaUiState.Vacio -> PantallaVacia(
                        titulo = "Todavía no hay recordatorios",
                        descripcion = "Creá el primero para empezar a organizar tus tareas.",
                        textoAccion = "Crear recordatorio",
                        onAccion = onCrearRecordatorio
                    )

                    is ListaUiState.Error -> PantallaError(
                        mensaje = uiState.mensaje,
                        onReintentar = onReintentar
                    )

                    is ListaUiState.ConDatos -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        LazyColumn(
                            modifier = Modifier.widthIn(max = 720.dp),
                            contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(uiState.recordatorios, key = { it.id }) { recordatorio ->
                                TarjetaRecordatorio(
                                    recordatorio = recordatorio,
                                    onClick = { onRecordatorioClick(recordatorio.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun VistaPreviaListado() {
    RecordatoriosTheme(dynamicColor = false) {
        PantallaListado(
            uiState = ListaUiState.ConDatos(recordatoriosSimulados()),
            estadoSync = EstadoSincronizacion(),
            onCrearRecordatorio = {},
            onRecordatorioClick = {},
            onReintentar = {},
            onSincronizar = {},
            onAbrirAjustes = {},
            onSimularDatos = {},
            onSimularVacio = {},
            onSimularErrorCarga = {},
            onSimularErrorGuardado = {}
        )
    }
}

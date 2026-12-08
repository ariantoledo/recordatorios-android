package com.teclab.recordatorios.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.teclab.recordatorios.data.prefs.FiltroPrioridad
import com.teclab.recordatorios.data.prefs.OrdenListado
import com.teclab.recordatorios.data.prefs.TemaApp
import com.teclab.recordatorios.data.remote.ModoServidor
import com.teclab.recordatorios.ui.components.textoUltimaSincronizacion
import com.teclab.recordatorios.ui.theme.RecordatoriosTheme
import com.teclab.recordatorios.ui.viewmodel.AjustesUiState

/**
 * Preferencias guardadas en DataStore (tema, completados, orden y filtro) y controles de
 * sincronización. No conoce el ViewModel ni el NavController: recibe estado y lambdas.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaAjustes(
    uiState: AjustesUiState,
    onVolver: () -> Unit,
    onTemaChange: (TemaApp) -> Unit,
    onMostrarCompletadosChange: (Boolean) -> Unit,
    onOrdenChange: (OrdenListado) -> Unit,
    onFiltroPrioridadChange: (FiltroPrioridad) -> Unit,
    onSincronizar: () -> Unit,
    onModoRedChange: (ModoServidor) -> Unit,
    onCerrarSesion: () -> Unit,
    onProbarAccesoAjeno: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Ajustes") },
                navigationIcon = {
                    IconButton(onClick = onVolver) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val prefs = uiState.preferencias

                Seccion("Cuenta") {
                    Text(
                        text = uiState.email ?: "Sin sesión",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = "Tus recordatorios están asociados a esta cuenta y solo vos podés verlos.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onCerrarSesion, enabled = !uiState.cerrandoSesion) {
                        Text(if (uiState.cerrandoSesion) "Cerrando sesión…" else "Cerrar sesión")
                    }
                }

                Seccion("Apariencia") {
                    GrupoOpciones(
                        opciones = TemaApp.entries,
                        seleccionada = prefs.tema,
                        etiqueta = { it.etiqueta },
                        onSeleccion = onTemaChange
                    )
                }

                Seccion("Listado") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = prefs.mostrarCompletados,
                                role = Role.Switch,
                                onValueChange = onMostrarCompletadosChange
                            )
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Mostrar recordatorios completados", modifier = Modifier.weight(1f))
                        Switch(checked = prefs.mostrarCompletados, onCheckedChange = null)
                    }
                    Text("Ordenar por", style = MaterialTheme.typography.labelLarge)
                    GrupoOpciones(
                        opciones = OrdenListado.entries,
                        seleccionada = prefs.orden,
                        etiqueta = { it.etiqueta },
                        onSeleccion = onOrdenChange
                    )
                    Text("Filtrar por prioridad", style = MaterialTheme.typography.labelLarge)
                    GrupoOpciones(
                        opciones = FiltroPrioridad.entries,
                        seleccionada = prefs.filtroPrioridad,
                        etiqueta = { it.etiqueta },
                        onSeleccion = onFiltroPrioridadChange
                    )
                }

                Seccion("Sincronización") {
                    Text(
                        text = "Pendientes: ${uiState.sync.pendientes} · Con error: ${uiState.sync.conError}",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = textoUltimaSincronizacion(uiState.sync),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onSincronizar, enabled = !uiState.sync.enCurso) {
                        Text(if (uiState.sync.enCurso) "Sincronizando…" else "Sincronizar ahora")
                    }
                }

                if (uiState.herramientasPrueba) {
                    Seccion("Seguridad (pruebas)") {
                        Text(
                            text = "Intenta leer los datos de otra cuenta. El servicio debe rechazarlo.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "UID de esta cuenta: ${uiState.uid ?: "-"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(onClick = onProbarAccesoAjeno, enabled = !uiState.probandoAcceso) {
                            Text(if (uiState.probandoAcceso) "Probando…" else "Probar acceso a otra cuenta")
                        }
                        uiState.resultadoPruebaAcceso?.let {
                            Text(text = it, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                Seccion("Acerca de") {
                    Text(text = "Versión ${uiState.versionName}", style = MaterialTheme.typography.bodyMedium)
                }

                if (uiState.servidorSimulado) {
                    Seccion("Fallos simulados del servicio (pruebas)") {
                        Text(
                            text = "Elegí qué respuesta da el servicio para comprobar cada situación.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        GrupoOpciones(
                            opciones = ModoServidor.entries,
                            seleccionada = uiState.modoRed,
                            etiqueta = { it.etiqueta },
                            onSeleccion = onModoRedChange
                        )
                        Text(
                            text = "Peticiones enviadas al servicio: ${uiState.peticiones}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Seccion(titulo: String, contenido: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = titulo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            contenido()
        }
    }
}

/** Lista de opciones excluyentes (RadioButton) accesible: toda la fila es seleccionable. */
@Composable
private fun <T> GrupoOpciones(
    opciones: List<T>,
    seleccionada: T,
    etiqueta: (T) -> String,
    onSeleccion: (T) -> Unit
) {
    Column(modifier = Modifier.selectableGroup()) {
        opciones.forEach { opcion ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = opcion == seleccionada,
                        onClick = { onSeleccion(opcion) },
                        role = Role.RadioButton
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = opcion == seleccionada, onClick = null)
                Text(text = etiqueta(opcion), modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun VistaPreviaAjustes() {
    RecordatoriosTheme(dynamicColor = false) {
        PantallaAjustes(
            uiState = AjustesUiState(servidorSimulado = true),
            onVolver = {},
            onTemaChange = {},
            onMostrarCompletadosChange = {},
            onOrdenChange = {},
            onFiltroPrioridadChange = {},
            onSincronizar = {},
            onModoRedChange = {},
            onCerrarSesion = {},
            onProbarAccesoAjeno = {}
        )
    }
}

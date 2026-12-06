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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.teclab.recordatorios.data.recordatoriosSimulados
import com.teclab.recordatorios.model.EstadoRecordatorio
import com.teclab.recordatorios.model.Recordatorio
import com.teclab.recordatorios.ui.components.Insignia
import com.teclab.recordatorios.ui.components.InsigniaCategoria
import com.teclab.recordatorios.ui.components.PantallaCargando
import com.teclab.recordatorios.ui.components.PantallaError
import com.teclab.recordatorios.ui.components.PantallaVacia
import com.teclab.recordatorios.ui.components.colorDePrioridad
import com.teclab.recordatorios.ui.components.formatoFecha
import com.teclab.recordatorios.ui.components.textoDeEstado
import com.teclab.recordatorios.ui.theme.RecordatoriosTheme
import com.teclab.recordatorios.ui.viewmodel.DetalleUiState

/** Pantalla de detalle: muestra el registro completo obtenido a partir de su identificador. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaDetalle(
    uiState: DetalleUiState,
    onVolver: () -> Unit,
    onReintentar: () -> Unit,
    onAlternarCompletado: () -> Unit,
    onEliminar: () -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmarEliminacion by rememberSaveable { mutableStateOf(false) }

    if (confirmarEliminacion) {
        AlertDialog(
            onDismissRequest = { confirmarEliminacion = false },
            title = { Text("Eliminar recordatorio") },
            text = { Text("Se eliminará de este dispositivo y del servicio cuando haya conexión.") },
            confirmButton = {
                TextButton(onClick = { confirmarEliminacion = false; onEliminar() }) { Text("Eliminar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmarEliminacion = false }) { Text("Cancelar") }
            }
        )
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Detalle") },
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
        when (uiState) {
            is DetalleUiState.Cargando -> PantallaCargando(
                modifier = Modifier.padding(innerPadding),
                mensaje = "Cargando detalle…"
            )

            is DetalleUiState.NoEncontrado -> PantallaVacia(
                titulo = "No encontramos el recordatorio",
                descripcion = "Es posible que haya sido eliminado.",
                textoAccion = "Volver al listado",
                onAccion = onVolver,
                modifier = Modifier.padding(innerPadding)
            )

            is DetalleUiState.Eliminado -> Box(modifier = Modifier.fillMaxSize().padding(innerPadding))

            is DetalleUiState.Error -> PantallaError(
                mensaje = uiState.mensaje,
                onReintentar = onReintentar,
                modifier = Modifier.padding(innerPadding)
            )

            is DetalleUiState.Encontrado -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                ContenidoDetalle(
                    recordatorio = uiState.recordatorio,
                    onAlternarCompletado = onAlternarCompletado,
                    onEliminar = { confirmarEliminacion = true },
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ContenidoDetalle(
    recordatorio: Recordatorio,
    onAlternarCompletado: () -> Unit,
    onEliminar: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = recordatorio.titulo,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InsigniaCategoria(recordatorio)
                Insignia(
                    texto = "Prioridad ${recordatorio.prioridad.etiqueta}",
                    color = colorDePrioridad(recordatorio.prioridad)
                )
            }
            DatoDetalle("Estado", textoDeEstado(recordatorio.estado).removePrefix("Estado: "))
            DatoDetalle("Descripción", recordatorio.descripcion ?: "Sin descripción")
            DatoDetalle(
                "Fecha límite",
                recordatorio.fechaLimite?.format(formatoFecha) ?: "Sin fecha límite"
            )
            DatoDetalle("Ubicación", recordatorio.ubicacion?.nombre ?: "Sin ubicación")
            DatoDetalle("Sincronización", recordatorio.sync.etiqueta)
            DatoDetalle("Identificador", recordatorio.id.toString())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAlternarCompletado) {
                    Text(
                        if (recordatorio.estado is EstadoRecordatorio.Completado) "Marcar pendiente"
                        else "Marcar completado"
                    )
                }
                OutlinedButton(onClick = onEliminar) { Text("Eliminar") }
            }
        }
    }
}

@Composable
private fun DatoDetalle(etiqueta: String, valor: String) {
    Column {
        Text(
            text = etiqueta,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(text = valor, style = MaterialTheme.typography.bodyLarge)
    }
}

@Preview(showBackground = true)
@Composable
private fun VistaPreviaDetalle() {
    RecordatoriosTheme(dynamicColor = false) {
        PantallaDetalle(
            uiState = DetalleUiState.Encontrado(recordatoriosSimulados().first()),
            onVolver = {},
            onReintentar = {},
            onAlternarCompletado = {},
            onEliminar = {}
        )
    }
}

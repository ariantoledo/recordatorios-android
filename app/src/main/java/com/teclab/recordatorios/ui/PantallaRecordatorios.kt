package com.teclab.recordatorios.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.teclab.recordatorios.data.etiquetasPorCategoria
import com.teclab.recordatorios.data.filtrarPorEstado
import com.teclab.recordatorios.data.filtrarPorPrioridad
import com.teclab.recordatorios.data.prioridades
import com.teclab.recordatorios.data.recordatoriosSimulados
import com.teclab.recordatorios.model.EstadoRecordatorio
import com.teclab.recordatorios.model.EtiquetaCategoria
import com.teclab.recordatorios.model.Prioridad
import com.teclab.recordatorios.model.Recordatorio
import com.teclab.recordatorios.ui.theme.RecordatoriosTheme
import java.time.format.DateTimeFormatter
import kotlin.reflect.KClass

private val filtrosEstado: List<Pair<String, KClass<out EstadoRecordatorio>>> = listOf(
    "Pendiente" to EstadoRecordatorio.Pendiente::class,
    "Completado" to EstadoRecordatorio.Completado::class,
    "Postergado" to EstadoRecordatorio.Postergado::class
)

private val formatoFecha = DateTimeFormatter.ofPattern("dd/MM/yyyy")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaRecordatorios(
    recordatorios: List<Recordatorio>,
    modifier: Modifier = Modifier
) {
    // Estado de los filtros (null = sin filtro)
    var estadoElegido by remember { mutableStateOf<KClass<out EstadoRecordatorio>?>(null) }
    var prioridadElegida by remember { mutableStateOf<Prioridad?>(null) }

    val visibles = recordatorios
        .let { lista -> estadoElegido?.let { lista.filtrarPorEstado(it) } ?: lista }
        .let { lista -> prioridadElegida?.let { lista.filtrarPorPrioridad(it) } ?: lista }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Mis recordatorios") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtrosEstado) { (nombre, tipo) ->
                    FilterChip(
                        selected = estadoElegido == tipo,
                        onClick = { estadoElegido = if (estadoElegido == tipo) null else tipo },
                        label = { Text(nombre) }
                    )
                }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(prioridades) { prioridad ->
                    FilterChip(
                        selected = prioridadElegida == prioridad,
                        onClick = {
                            prioridadElegida = if (prioridadElegida == prioridad) null else prioridad
                        },
                        label = { Text("Prioridad ${prioridad.etiqueta}") }
                    )
                }
            }

            Text(
                text = "${visibles.size} de ${recordatorios.size} recordatorios",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            if (visibles.isEmpty()) {
                Text(
                    text = "No hay recordatorios con esos filtros.",
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(visibles, key = { it.id }) { recordatorio ->
                        TarjetaRecordatorio(recordatorio)
                    }
                }
            }
        }
    }
}

@Composable
fun TarjetaRecordatorio(recordatorio: Recordatorio, modifier: Modifier = Modifier) {
    val etiqueta = etiquetasPorCategoria[recordatorio.categoria]
        ?: EtiquetaCategoria(recordatorio.categoria.nombre, 0xFF757575)
    val completado = recordatorio.estado is EstadoRecordatorio.Completado

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = recordatorio.titulo,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (completado) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onSurface
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Insignia(texto = etiqueta.texto, color = Color(etiqueta.colorArgb))
                Insignia(
                    texto = "Prioridad ${recordatorio.prioridad.etiqueta}",
                    color = colorDePrioridad(recordatorio.prioridad)
                )
            }

            Text(
                text = textoDeEstado(recordatorio.estado),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            recordatorio.descripcion?.let {
                Text(text = it, style = MaterialTheme.typography.bodySmall)
            }
            recordatorio.fechaLimite?.let {
                Text(
                    text = "Fecha límite: ${it.format(formatoFecha)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            recordatorio.ubicacion?.let {
                Text(text = "Lugar: ${it.nombre}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Insignia(texto: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.15f)
    ) {
        Text(
            text = texto,
            color = color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

private fun colorDePrioridad(prioridad: Prioridad): Color = when (prioridad) {
    Prioridad.Alta -> Color(0xFFC62828)
    Prioridad.Media -> Color(0xFFEF6C00)
    Prioridad.Baja -> Color(0xFF2E7D32)
}

private fun textoDeEstado(estado: EstadoRecordatorio): String = when (estado) {
    is EstadoRecordatorio.Pendiente -> "Estado: Pendiente"
    is EstadoRecordatorio.Completado -> "Estado: Completado"
    is EstadoRecordatorio.Postergado -> "Estado: Postergado hasta ${estado.hasta.format(formatoFecha)}"
}

@Preview(showBackground = true)
@Composable
private fun VistaPreviaPantalla() {
    RecordatoriosTheme(dynamicColor = false) {
        PantallaRecordatorios(recordatorios = recordatoriosSimulados())
    }
}

package com.teclab.recordatorios.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.teclab.recordatorios.data.etiquetasPorCategoria
import com.teclab.recordatorios.model.EstadoRecordatorio
import com.teclab.recordatorios.model.EstadoSync
import com.teclab.recordatorios.model.EtiquetaCategoria
import com.teclab.recordatorios.model.Prioridad
import com.teclab.recordatorios.model.Recordatorio
import java.time.format.DateTimeFormatter

val formatoFecha: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

/** Tarjeta reutilizable: recibe los datos, informa la selección mediante onClick y admite un modifier. */
@Composable
fun TarjetaRecordatorio(
    recordatorio: Recordatorio,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val completado = recordatorio.estado is EstadoRecordatorio.Completado

    Card(onClick = onClick, modifier = modifier.fillMaxWidth()) {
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
                InsigniaCategoria(recordatorio)
                Insignia(
                    texto = "Prioridad ${recordatorio.prioridad.etiqueta}",
                    color = colorDePrioridad(recordatorio.prioridad)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = textoDeEstado(recordatorio.estado),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Insignia(
                    texto = recordatorio.sync.etiqueta,
                    color = colorDeSincronizacion(recordatorio.sync)
                )
            }
        }
    }
}

@Composable
fun InsigniaCategoria(recordatorio: Recordatorio, modifier: Modifier = Modifier) {
    val etiqueta = etiquetasPorCategoria[recordatorio.categoria]
        ?: EtiquetaCategoria(recordatorio.categoria.nombre, 0xFF757575)
    Insignia(texto = etiqueta.texto, color = Color(etiqueta.colorArgb), modifier = modifier)
}

@Composable
fun Insignia(texto: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.15f),
        modifier = modifier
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

fun colorDePrioridad(prioridad: Prioridad): Color = when (prioridad) {
    Prioridad.Alta -> Color(0xFFC62828)
    Prioridad.Media -> Color(0xFFEF6C00)
    Prioridad.Baja -> Color(0xFF2E7D32)
}

fun colorDeSincronizacion(sync: EstadoSync): Color = when (sync) {
    EstadoSync.Sincronizado -> Color(0xFF2E7D32)
    EstadoSync.Pendiente -> Color(0xFFEF6C00)
    EstadoSync.Error -> Color(0xFFC62828)
}

fun textoDeEstado(estado: EstadoRecordatorio): String = when (estado) {
    is EstadoRecordatorio.Pendiente -> "Estado: Pendiente"
    is EstadoRecordatorio.Completado -> "Estado: Completado"
    is EstadoRecordatorio.Postergado -> "Estado: Postergado hasta ${estado.hasta.format(formatoFecha)}"
}

package com.teclab.recordatorios.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.teclab.recordatorios.data.EstadoSincronizacion
import com.teclab.recordatorios.data.MotivoFallo
import com.teclab.recordatorios.data.ResultadoSincronizacion
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val formatoHora: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

fun textoMotivo(motivo: MotivoFallo): String = when (motivo) {
    MotivoFallo.SIN_CONEXION -> "sin conexión"
    MotivoFallo.TIMEOUT -> "el servicio no respondió a tiempo"
    MotivoFallo.ERROR_SERVIDOR -> "error del servidor"
    MotivoFallo.SOLICITUD_INVALIDA -> "el servicio rechazó la solicitud"
    MotivoFallo.RESPUESTA_INVALIDA -> "respuesta ilegible del servicio"
    MotivoFallo.SIN_SESION -> "la sesión no está activa"
    MotivoFallo.ACCESO_DENEGADO -> "acceso denegado por las reglas de seguridad"
}

fun textoUltimaSincronizacion(estado: EstadoSincronizacion): String {
    val hora = estado.ultimaSincronizacionMs?.let {
        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(formatoHora)
    }
    return when (val r = estado.ultimoResultado) {
        null, ResultadoSincronizacion.OmitidaEnCurso -> "Todavía no se sincronizó en esta sesión."
        is ResultadoSincronizacion.Exitosa ->
            "Última sincronización correcta a las $hora (enviados: ${r.enviados}, recibidos: ${r.recibidos})."
        is ResultadoSincronizacion.Fallida ->
            "Último intento fallido a las $hora: ${textoMotivo(r.motivo)}."
    }
}

/** Franja que informa si hay datos pendientes de sincronizar, con error, o si todo está al día. */
@Composable
fun BannerSincronizacion(estado: EstadoSincronizacion, modifier: Modifier = Modifier) {
    val falla = (estado.ultimoResultado as? ResultadoSincronizacion.Fallida)?.motivo
    val texto = when {
        estado.enCurso -> "Sincronizando…"
        estado.conError > 0 ->
            "${cantidad(estado.conError)} con error de sincronización. Tocá el botón de actualizar para reintentar."
        estado.pendientes > 0 ->
            "${cantidad(estado.pendientes)} por sincronizar" + (falla?.let { " · ${textoMotivo(it)}" } ?: "")
        else -> "Todo sincronizado"
    }
    val fondo = when {
        estado.conError > 0 -> MaterialTheme.colorScheme.errorContainer
        estado.pendientes > 0 && !estado.enCurso -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val contenido = when {
        estado.conError > 0 -> MaterialTheme.colorScheme.onErrorContainer
        estado.pendientes > 0 && !estado.enCurso -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = fondo, modifier = modifier.fillMaxWidth()) {
        Text(
            text = texto,
            color = contenido,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}

private fun cantidad(n: Int): String = if (n == 1) "1 recordatorio" else "$n recordatorios"

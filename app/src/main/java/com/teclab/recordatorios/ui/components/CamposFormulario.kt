package com.teclab.recordatorios.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics

/**
 * Campo de texto controlado: el valor y los cambios viven fuera (state hoisting).
 * El error se comunica con isError, con texto y con una propiedad semántica,
 * de modo que el color no es el único recurso.
 */
@Composable
fun CampoTexto(
    valor: String,
    onValorChange: (String) -> Unit,
    etiqueta: String,
    modifier: Modifier = Modifier,
    mensajeError: String? = null,
    textoAyuda: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    minLineas: Int = 1
) {
    OutlinedTextField(
        value = valor,
        onValueChange = onValorChange,
        label = { Text(etiqueta) },
        isError = mensajeError != null,
        supportingText = {
            val texto = mensajeError ?: textoAyuda
            if (texto != null) Text(texto)
        },
        enabled = enabled,
        singleLine = singleLine,
        minLines = minLineas,
        modifier = modifier
            .fillMaxWidth()
            .semantics { if (mensajeError != null) error(mensajeError) }
    )
}

/** Campo de selección controlado (menú desplegable) con las mismas reglas de error que CampoTexto. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> CampoSeleccion(
    valorSeleccionado: T?,
    opciones: List<T>,
    textoDe: (T) -> String,
    onSeleccion: (T) -> Unit,
    etiqueta: String,
    modifier: Modifier = Modifier,
    mensajeError: String? = null,
    onAbrir: () -> Unit = {},
    enabled: Boolean = true
) {
    var expandido by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expandido,
        onExpandedChange = { quiereExpandir ->
            if (enabled) {
                expandido = quiereExpandir
                if (quiereExpandir) onAbrir()
            }
        },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = valorSeleccionado?.let(textoDe) ?: "",
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(etiqueta) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandido) },
            isError = mensajeError != null,
            supportingText = { if (mensajeError != null) Text(mensajeError) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
                .semantics { if (mensajeError != null) error(mensajeError) }
        )
        ExposedDropdownMenu(
            expanded = expandido,
            onDismissRequest = { expandido = false }
        ) {
            opciones.forEach { opcion ->
                DropdownMenuItem(
                    text = { Text(textoDe(opcion)) },
                    onClick = {
                        onSeleccion(opcion)
                        expandido = false
                    }
                )
            }
        }
    }
}

package com.teclab.recordatorios.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.teclab.recordatorios.data.categorias
import com.teclab.recordatorios.data.prioridades
import com.teclab.recordatorios.model.CampoFormulario
import com.teclab.recordatorios.model.Categoria
import com.teclab.recordatorios.model.DESCRIPCION_MAXIMA
import com.teclab.recordatorios.model.Prioridad
import com.teclab.recordatorios.ui.components.CampoSeleccion
import com.teclab.recordatorios.ui.components.CampoTexto
import com.teclab.recordatorios.ui.theme.RecordatoriosTheme
import com.teclab.recordatorios.ui.viewmodel.FormularioUiState

/** Pantalla de creación: formulario controlado, sin lógica de validación propia. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaCrear(
    uiState: FormularioUiState,
    onTituloChange: (String) -> Unit,
    onDescripcionChange: (String) -> Unit,
    onCategoriaChange: (Categoria) -> Unit,
    onPrioridadChange: (Prioridad) -> Unit,
    onCampoTocado: (CampoFormulario) -> Unit,
    onGuardar: () -> Unit,
    onCancelar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val errores = uiState.erroresVisibles
    val opcionesCategoria = categorias.toList()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Nuevo recordatorio") },
                navigationIcon = {
                    IconButton(onClick = onCancelar, enabled = !uiState.enviando) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cancelar y volver")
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
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CampoTexto(
                    valor = uiState.titulo,
                    onValorChange = onTituloChange,
                    etiqueta = "Título",
                    mensajeError = errores.titulo,
                    textoAyuda = "Al menos 4 caracteres",
                    enabled = !uiState.enviando
                )
                CampoTexto(
                    valor = uiState.descripcion,
                    onValorChange = onDescripcionChange,
                    etiqueta = "Descripción (opcional)",
                    mensajeError = errores.descripcion,
                    textoAyuda = "${uiState.descripcion.length}/$DESCRIPCION_MAXIMA",
                    enabled = !uiState.enviando,
                    singleLine = false,
                    minLineas = 3
                )
                CampoSeleccion(
                    valorSeleccionado = uiState.categoria,
                    opciones = opcionesCategoria,
                    textoDe = { it.nombre },
                    onSeleccion = onCategoriaChange,
                    etiqueta = "Categoría",
                    mensajeError = errores.categoria,
                    onAbrir = { onCampoTocado(CampoFormulario.CATEGORIA) },
                    enabled = !uiState.enviando
                )
                CampoSeleccion(
                    valorSeleccionado = uiState.prioridad,
                    opciones = prioridades,
                    textoDe = { it.etiqueta },
                    onSeleccion = onPrioridadChange,
                    etiqueta = "Prioridad",
                    mensajeError = errores.prioridad,
                    onAbrir = { onCampoTocado(CampoFormulario.PRIORIDAD) },
                    enabled = !uiState.enviando
                )

                // Error general de guardado: texto visible y anunciado por los lectores de pantalla.
                if (uiState.errorGuardado != null) {
                    Text(
                        text = uiState.errorGuardado,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
                    )
                }

                Spacer(modifier = Modifier.size(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
                ) {
                    OutlinedButton(onClick = onCancelar, enabled = !uiState.enviando) {
                        Text("Cancelar")
                    }
                    Button(onClick = onGuardar, enabled = uiState.puedeGuardar) {
                        if (uiState.enviando) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Guardando…")
                        } else {
                            Text("Guardar")
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun VistaPreviaCrear() {
    RecordatoriosTheme(dynamicColor = false) {
        PantallaCrear(
            uiState = FormularioUiState(titulo = "ab", camposTocados = setOf(CampoFormulario.TITULO)),
            onTituloChange = {},
            onDescripcionChange = {},
            onCategoriaChange = {},
            onPrioridadChange = {},
            onCampoTocado = {},
            onGuardar = {},
            onCancelar = {}
        )
    }
}

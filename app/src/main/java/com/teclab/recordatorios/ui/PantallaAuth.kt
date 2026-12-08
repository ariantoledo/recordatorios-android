package com.teclab.recordatorios.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.teclab.recordatorios.ui.theme.RecordatoriosTheme
import com.teclab.recordatorios.ui.viewmodel.AuthUiState

/** Pantalla de acceso: iniciar sesión o crear cuenta. Recibe estado y lambdas, sin conocer el ViewModel. */
@Composable
fun PantallaAuth(
    uiState: AuthUiState,
    onEmailChange: (String) -> Unit,
    onContrasenaChange: (String) -> Unit,
    onAlternarModo: () -> Unit,
    onEnviar: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(modifier = modifier) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Recordatorios",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = if (uiState.modoRegistro) "Creá tu cuenta" else "Iniciá sesión",
                    style = MaterialTheme.typography.titleMedium
                )

                if (uiState.sesionInvalida) {
                    Text(
                        text = "Tu sesión ya no es válida. Iniciá sesión de nuevo.",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }

                OutlinedTextField(
                    value = uiState.email,
                    onValueChange = onEmailChange,
                    label = { Text("Correo") },
                    singleLine = true,
                    enabled = !uiState.enProgreso,
                    isError = uiState.errorEmail != null,
                    supportingText = uiState.errorEmail?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = uiState.contrasena,
                    onValueChange = onContrasenaChange,
                    label = { Text("Contraseña") },
                    singleLine = true,
                    enabled = !uiState.enProgreso,
                    isError = uiState.errorContrasena != null,
                    supportingText = uiState.errorContrasena?.let { { Text(it) } },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onEnviar() }),
                    modifier = Modifier.fillMaxWidth()
                )

                uiState.errorGeneral?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }

                Button(
                    onClick = onEnviar,
                    enabled = !uiState.enProgreso,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (uiState.enProgreso) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Text(if (uiState.modoRegistro) "Crear cuenta" else "Iniciar sesión")
                    }
                }

                TextButton(onClick = onAlternarModo, enabled = !uiState.enProgreso) {
                    Text(if (uiState.modoRegistro) "Ya tengo cuenta" else "No tengo cuenta: crear una")
                }
            }
        }
    }
}

/** Pantalla mientras se comprueba si hay una sesión guardada. */
@Composable
fun PantallaVerificandoSesion(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Preview(showBackground = true)
@Composable
private fun VistaPreviaAuth() {
    RecordatoriosTheme(dynamicColor = false) {
        PantallaAuth(
            uiState = AuthUiState(email = "ari@ejemplo.com"),
            onEmailChange = {},
            onContrasenaChange = {},
            onAlternarModo = {},
            onEnviar = {}
        )
    }
}

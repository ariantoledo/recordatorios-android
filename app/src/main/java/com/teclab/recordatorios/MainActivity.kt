package com.teclab.recordatorios

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teclab.recordatorios.data.prefs.PreferenciasUsuario
import com.teclab.recordatorios.data.prefs.TemaApp
import com.teclab.recordatorios.navigation.AppNavHost
import com.teclab.recordatorios.ui.theme.RecordatoriosTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val contenedor = (application as RecordatoriosApp).contenedor
        setContent {
            // El tema sale de las preferencias guardadas en DataStore.
            val preferencias by contenedor.preferencias.preferencias
                .collectAsStateWithLifecycle(initialValue = PreferenciasUsuario())
            val oscuro = when (preferencias.tema) {
                TemaApp.SISTEMA -> isSystemInDarkTheme()
                TemaApp.CLARO -> false
                TemaApp.OSCURO -> true
            }
            RecordatoriosTheme(darkTheme = oscuro) {
                AppNavHost(
                    repositorio = contenedor.repositorio,
                    simulador = contenedor.repositorio,
                    preferencias = contenedor.preferencias,
                    controlRed = contenedor.controlRed
                )
            }
        }
    }
}

package com.teclab.recordatorios

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.teclab.recordatorios.navigation.AppNavHost
import com.teclab.recordatorios.ui.theme.RecordatoriosTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repositorio = (application as RecordatoriosApp).repositorio
        setContent {
            RecordatoriosTheme {
                AppNavHost(repositorio = repositorio, simulador = repositorio)
            }
        }
    }
}

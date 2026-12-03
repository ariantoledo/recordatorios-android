package com.teclab.recordatorios

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import com.teclab.recordatorios.data.recordatoriosSimulados
import com.teclab.recordatorios.ui.PantallaRecordatorios
import com.teclab.recordatorios.ui.theme.RecordatoriosTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RecordatoriosTheme {
                val recordatorios = remember { recordatoriosSimulados() }
                PantallaRecordatorios(recordatorios = recordatorios)
            }
        }
    }
}

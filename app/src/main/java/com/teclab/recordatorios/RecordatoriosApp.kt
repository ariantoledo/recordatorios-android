package com.teclab.recordatorios

import android.app.Application
import com.teclab.recordatorios.data.RecordatoriosRepositoryEnMemoria

/**
 * Application: vive mientras viva el proceso, por lo que el repositorio en memoria
 * sobrevive a la recreación de la Activity (por ejemplo, al rotar el dispositivo).
 * En el módulo de persistencia se reemplazará por una implementación con base de datos.
 */
class RecordatoriosApp : Application() {
    val repositorio: RecordatoriosRepositoryEnMemoria by lazy { RecordatoriosRepositoryEnMemoria() }
}

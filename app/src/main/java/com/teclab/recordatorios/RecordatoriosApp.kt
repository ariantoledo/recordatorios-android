package com.teclab.recordatorios

import android.app.Application
import com.teclab.recordatorios.data.ContenedorApp

/**
 * Application: vive mientras viva el proceso. Crea una sola vez el contenedor de dependencias
 * (Room, DataStore, Firebase y repositorio), que sobrevive a la recreación de las Activity.
 */
class RecordatoriosApp : Application() {
    val contenedor: ContenedorApp by lazy { ContenedorApp(this) }
}

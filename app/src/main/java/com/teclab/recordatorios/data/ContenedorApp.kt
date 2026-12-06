package com.teclab.recordatorios.data

import android.content.Context
import com.teclab.recordatorios.BuildConfig
import com.teclab.recordatorios.data.local.EjecutorTransaccionesRoom
import com.teclab.recordatorios.data.local.RecordatoriosDatabase
import com.teclab.recordatorios.data.prefs.PreferenciasDataStore
import com.teclab.recordatorios.data.prefs.PreferenciasRepository
import com.teclab.recordatorios.data.prefs.dataStorePreferencias
import com.teclab.recordatorios.data.remote.ControlRed
import com.teclab.recordatorios.data.remote.InterceptorServidorSimulado
import com.teclab.recordatorios.data.remote.ServidorSimulado
import com.teclab.recordatorios.data.remote.crearApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * Contenedor de dependencias: crea una sola vez la base de datos, DataStore, el cliente de red y
 * el repositorio. Vive en la clase Application, por lo que sobrevive a la recreación de las Activity.
 */
class ContenedorApp(contexto: Context) {

    private val aplicacion = contexto.applicationContext

    /** Alcance de la aplicación para las sincronizaciones en segundo plano. */
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val baseDeDatos = RecordatoriosDatabase.obtener(aplicacion)

    val preferencias: PreferenciasRepository = PreferenciasDataStore(aplicacion.dataStorePreferencias)

    private val monitor = MonitorConectividad(aplicacion)

    private val servidorSimulado: ServidorSimulado? =
        if (BuildConfig.USAR_SERVIDOR_SIMULADO) ServidorSimulado(File(aplicacion.filesDir, "servidor_simulado.json")) else null

    private val api = crearApi(
        urlBase = BuildConfig.API_BASE_URL,
        interceptorSimulado = servidorSimulado?.let { InterceptorServidorSimulado(it, monitor::hayConexion) }
    )

    val repositorio = RecordatoriosRepositoryLocalFirst(
        dao = baseDeDatos.recordatorioDao(),
        api = api,
        preferencias = preferencias,
        transacciones = EjecutorTransaccionesRoom(baseDeDatos),
        alcance = alcance
    )

    /** Controles de la red simulada (null si se configuró un servicio real). */
    val controlRed: ControlRed? = servidorSimulado

    init {
        // Al abrir la app y cada vez que vuelve la conectividad se intenta sincronizar.
        alcance.launch { repositorio.sincronizar() }
        monitor.alRecuperarConexion { alcance.launch { repositorio.sincronizar() } }
    }
}

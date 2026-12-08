package com.teclab.recordatorios.data

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.teclab.recordatorios.BuildConfig
import com.teclab.recordatorios.data.auth.AuthRepository
import com.teclab.recordatorios.data.auth.AuthRepositoryFirebase
import com.teclab.recordatorios.data.auth.EstadoSesion
import com.teclab.recordatorios.data.local.EjecutorTransaccionesRoom
import com.teclab.recordatorios.data.local.RecordatoriosDatabase
import com.teclab.recordatorios.data.prefs.PreferenciasDataStore
import com.teclab.recordatorios.data.prefs.PreferenciasRepository
import com.teclab.recordatorios.data.prefs.dataStorePreferencias
import com.teclab.recordatorios.data.remote.ControlRed
import com.teclab.recordatorios.data.remote.FuenteRemota
import com.teclab.recordatorios.data.remote.FuenteRemotaConFallos
import com.teclab.recordatorios.data.remote.FuenteRemotaFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Contenedor de dependencias. Es el único lugar que conoce Firebase: la interfaz y los ViewModels
 * reciben interfaces (AuthRepository, RecordatoriosRepository) y nunca tipos del proveedor.
 */
class ContenedorApp(contexto: Context) {

    private val aplicacion = contexto.applicationContext

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val baseDeDatos = RecordatoriosDatabase.obtener(aplicacion)

    val preferencias: PreferenciasRepository = PreferenciasDataStore(aplicacion.dataStorePreferencias)

    private val monitor = MonitorConectividad(aplicacion)

    // --- Firebase (detrás de la capa de datos) ---
    private val firebaseAuth = FirebaseAuth.getInstance()

    private val firestore = FirebaseFirestore.getInstance().apply {
        // Room es el almacenamiento local: se evita una segunda caché persistente de Firestore
        // (así los datos de una cuenta no quedan guardados en otro lugar del dispositivo).
        firestoreSettings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
            .build()
    }

    val autenticacion: AuthRepository = AuthRepositoryFirebase(firebaseAuth)

    /** uid de la cuenta activa (null si no hay sesión); es lo que aísla los datos por cuenta. */
    private val uidActual: StateFlow<String?> = autenticacion.estado
        .map { (it as? EstadoSesion.Activa)?.uid }
        .distinctUntilChanged()
        .stateIn(alcance, SharingStarted.Eagerly, (autenticacion.estado.value as? EstadoSesion.Activa)?.uid)

    private val firestoreRemoto: FuenteRemota = FuenteRemotaFirestore(
        firestore = firestore,
        raiz = BuildConfig.RAIZ_USUARIOS,
        hayConexion = monitor::hayConexion
    )

    /** Solo en el flavor dev se envuelve con el simulador de fallos para probar escenarios. */
    private val simulador: FuenteRemotaConFallos? =
        if (BuildConfig.HERRAMIENTAS_PRUEBA) FuenteRemotaConFallos(firestoreRemoto) else null

    val repositorio = RecordatoriosRepositoryLocalFirst(
        dao = baseDeDatos.recordatorioDao(),
        remota = simulador ?: firestoreRemoto,
        preferencias = preferencias,
        transacciones = EjecutorTransaccionesRoom(baseDeDatos),
        alcance = alcance,
        uidActual = uidActual
    )

    /** Controles de red simulada (null en prod). */
    val controlRed: ControlRed? = simulador

    init {
        // Sincroniza al activarse una sesión y cada vez que vuelve la conectividad.
        alcance.launch {
            uidActual.collect { uid -> if (uid != null) repositorio.sincronizar() }
        }
        monitor.alRecuperarConexion { alcance.launch { repositorio.sincronizar() } }
        // Al abrir la app comprueba que la sesión guardada siga siendo válida.
        alcance.launch { autenticacion.verificarSesion() }
    }

    /** Cierra sesión: primero limpia la copia local sincronizada de la cuenta, luego sale. */
    suspend fun cerrarSesion() {
        val uid = uidActual.value
        if (uid != null) repositorio.alCerrarSesion(uid)
        autenticacion.cerrarSesion()
    }
}

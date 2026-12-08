package com.teclab.recordatorios.data

import com.teclab.recordatorios.model.Recordatorio
import kotlinx.coroutines.flow.Flow

/**
 * Contrato que usan los ViewModels. La interfaz trabaja siempre con datos locales (Room);
 * la conectividad y los DTO quedan ocultos detrás de esta interfaz.
 */
interface RecordatoriosRepository {

    /** Listado local, con las preferencias (filtro, orden, completados) ya aplicadas. */
    fun observarRecordatorios(): Flow<List<Recordatorio>>

    /** Emite el recordatorio y sus cambios; null si no existe o fue eliminado. */
    fun observarRecordatorio(id: Int): Flow<Recordatorio?>

    /** Guarda primero en Room (queda pendiente de sincronizar) y devuelve el registro guardado. */
    suspend fun guardarRecordatorio(recordatorio: Recordatorio): Recordatorio

    suspend fun actualizarRecordatorio(recordatorio: Recordatorio)

    suspend fun eliminarRecordatorio(id: Int)

    fun observarEstadoSincronizacion(): Flow<EstadoSincronizacion>

    /**
     * Intenta sincronizar con el servicio. Si ya hay una sincronización en curso devuelve
     * OmitidaEnCurso sin iniciar otra, de modo que varios eventos simultáneos no duplican operaciones.
     */
    suspend fun sincronizar(reintentarErrores: Boolean = false): ResultadoSincronizacion

    /**
     * Se llama al cerrar sesión: borra de este dispositivo las copias ya sincronizadas de la cuenta
     * (están en la nube) y conserva lo pendiente para no perder cambios. Otra cuenta nunca ve esos datos.
     */
    suspend fun alCerrarSesion(uid: String)

    /** Prueba de seguridad: intenta leer datos de otra cuenta; el servicio debe rechazarlo. */
    suspend fun probarAccesoAjeno(uidAjeno: String): ResultadoPruebaAcceso
}

/** Resultado de intentar acceder a los datos de otra cuenta. */
sealed interface ResultadoPruebaAcceso {
    /** El servicio rechazó el acceso: es lo esperado (las reglas de seguridad funcionan). */
    data class Denegado(val codigo: Int) : ResultadoPruebaAcceso

    /** El servicio PERMITIÓ el acceso: las reglas están mal configuradas. */
    data class Permitido(val registrosVisibles: Int) : ResultadoPruebaAcceso

    /** No se pudo concluir (sin conexión, timeout, etc.). */
    data class NoConcluyente(val motivo: MotivoFallo) : ResultadoPruebaAcceso
}

/** Mecanismo de simulación para comprobar los estados de la pantalla de listado. */
interface ControlSimulacion {
    /** Carga los recordatorios de ejemplo en Room (sin duplicarlos si ya están). */
    suspend fun usarDatosDeEjemplo()

    /** Elimina todos los recordatorios para mostrar el estado vacío. */
    suspend fun usarListaVacia()

    /** La próxima lectura del listado falla una vez (error de almacenamiento simulado). */
    fun fallarProximaCarga()

    /** El próximo guardado falla una vez (error de almacenamiento simulado). */
    fun fallarProximoGuardado()
}

enum class MotivoFallo {
    SIN_CONEXION, TIMEOUT, ERROR_SERVIDOR, SOLICITUD_INVALIDA, RESPUESTA_INVALIDA,

    /** No hay sesión activa o el servicio no reconoce la sesión (401). */
    SIN_SESION,

    /** Las reglas de seguridad del servicio rechazaron la operación (403). */
    ACCESO_DENEGADO
}

sealed interface ResultadoSincronizacion {
    data class Exitosa(val enviados: Int, val recibidos: Int) : ResultadoSincronizacion
    data object OmitidaEnCurso : ResultadoSincronizacion
    data class Fallida(val motivo: MotivoFallo) : ResultadoSincronizacion
}

/** Estado de la sincronización que muestra la interfaz. */
data class EstadoSincronizacion(
    val enCurso: Boolean = false,
    val pendientes: Int = 0,
    val conError: Int = 0,
    val ultimoResultado: ResultadoSincronizacion? = null,
    val ultimaSincronizacionMs: Long? = null
)

package com.teclab.recordatorios.data.remote

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Condición de red que se quiere simular (solo en el flavor dev, para probar cada escenario). */
enum class ModoServidor(val etiqueta: String) {
    NORMAL("Normal (servicio disponible)"),
    SIN_CONEXION("Sin conexión"),
    ERROR_SERVIDOR("Error del servidor (500)"),
    TIMEOUT("Timeout (sin respuesta)"),
    SOLICITUD_INVALIDA("Solicitud inválida (400)")
}

/** Controles que la pantalla de ajustes usa para provocar cada situación de red. */
interface ControlRed {
    val modo: StateFlow<ModoServidor>
    val peticiones: StateFlow<Int>
    fun cambiarModo(modo: ModoServidor)
}

/**
 * Decorador de [FuenteRemota]: antes de delegar en la fuente real puede simular un fallo de red.
 * Permite demostrar el comportamiento offline y los reintentos sin tocar el teléfono ni el servicio.
 * En el flavor prod no se instala (la app usa directamente la fuente real).
 */
class FuenteRemotaConFallos(
    private val real: FuenteRemota,
    private val latenciaMs: Long = 400L
) : FuenteRemota, ControlRed {

    private val _modo = MutableStateFlow(ModoServidor.NORMAL)
    override val modo: StateFlow<ModoServidor> = _modo.asStateFlow()

    private val _peticiones = MutableStateFlow(0)
    override val peticiones: StateFlow<Int> = _peticiones.asStateFlow()

    override fun cambiarModo(modo: ModoServidor) {
        _modo.value = modo
    }

    private suspend fun <T> conModo(real: suspend () -> ResultadoRemoto<T>): ResultadoRemoto<T> {
        _peticiones.update { it + 1 }
        delay(latenciaMs)
        return when (_modo.value) {
            ModoServidor.NORMAL -> real()
            ModoServidor.SIN_CONEXION -> ResultadoRemoto.SinConexion
            ModoServidor.ERROR_SERVIDOR -> ResultadoRemoto.ErrorServidor(500)
            ModoServidor.TIMEOUT -> ResultadoRemoto.Timeout
            ModoServidor.SOLICITUD_INVALIDA -> ResultadoRemoto.SolicitudInvalida(400, "Solicitud inválida simulada")
        }
    }

    override suspend fun listar(uid: String) = conModo { real.listar(uid) }
    override suspend fun guardar(uid: String, recordatorio: RecordatorioDto) = conModo { real.guardar(uid, recordatorio) }
    override suspend fun eliminar(uid: String, clientId: String) = conModo { real.eliminar(uid, clientId) }

    /** La prueba de seguridad siempre va al servicio real: no tiene sentido simularla. */
    override suspend fun probarAccesoAjeno(uidAjeno: String) = real.probarAccesoAjeno(uidAjeno)
}

package com.teclab.recordatorios.data.remote

/**
 * Fuente de datos remota de los recordatorios de UNA cuenta. El repositorio solo conoce esta
 * interfaz: no sabe si detrás hay Firestore u otro servicio (por eso se puede probar con una
 * implementación falsa y cambiar de proveedor sin tocar ViewModels ni pantallas).
 *
 * Todas las operaciones son idempotentes: se identifican con el clientId del recordatorio.
 */
interface FuenteRemota {

    /** Todos los recordatorios de la cuenta [uid]. */
    suspend fun listar(uid: String): ResultadoRemoto<List<RecordatorioDto>>

    /** Crea o modifica el recordatorio (mismo clientId = mismo registro remoto, nunca una copia). */
    suspend fun guardar(uid: String, recordatorio: RecordatorioDto): ResultadoRemoto<Unit>

    /** Elimina el recordatorio; si ya no existía, también se considera logrado. */
    suspend fun eliminar(uid: String, clientId: String): ResultadoRemoto<Unit>

    /**
     * Prueba de seguridad: intenta leer los recordatorios de OTRA cuenta con la sesión actual.
     * Con reglas correctas el servicio debe rechazarlo (SolicitudInvalida con código 403).
     */
    suspend fun probarAccesoAjeno(uidAjeno: String): ResultadoRemoto<Int>
}

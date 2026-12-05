package com.teclab.recordatorios.data

import com.teclab.recordatorios.model.Recordatorio
import kotlinx.coroutines.flow.Flow

/**
 * Contrato de acceso a los recordatorios. Los ViewModels dependen de esta interfaz y no de
 * una lista concreta: cuando se incorpore persistencia local solo habrá que proporcionar
 * otra implementación, sin modificar pantallas ni componentes.
 */
interface RecordatoriosRepository {

    /** Emite la lista actual y vuelve a emitir cada vez que cambia. Puede fallar con una excepción. */
    fun observarRecordatorios(): Flow<List<Recordatorio>>

    /** Devuelve el recordatorio con ese identificador o null si no existe. */
    suspend fun obtenerRecordatorio(id: Int): Recordatorio?

    /** Guarda un recordatorio nuevo y devuelve la versión guardada (con su identificador). */
    suspend fun guardarRecordatorio(recordatorio: Recordatorio): Recordatorio
}

/** Mecanismo de simulación para comprobar todos los estados sin base de datos ni servicio remoto. */
interface ControlSimulacion {
    fun usarDatosDeEjemplo()
    fun usarListaVacia()
    fun fallarProximaCarga()
    fun fallarProximoGuardado()
}

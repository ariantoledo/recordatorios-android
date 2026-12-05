package com.teclab.recordatorios.data

import com.teclab.recordatorios.model.Recordatorio
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import java.io.IOException

/**
 * Implementación en memoria. Simula la latencia de una fuente real con delay() y permite
 * provocar un error de carga o de guardado (una sola vez) para comprobar los estados de error.
 */
class RecordatoriosRepositoryEnMemoria(
    private val datosDeEjemplo: List<Recordatorio> = recordatoriosSimulados(),
    private val retardoMs: Long = 800L
) : RecordatoriosRepository, ControlSimulacion {

    private val datos = MutableStateFlow(datosDeEjemplo)
    private var siguienteId = (datosDeEjemplo.maxOfOrNull { it.id } ?: 0) + 1

    @Volatile
    private var fallarCarga = false

    @Volatile
    private var fallarGuardado = false

    override fun observarRecordatorios(): Flow<List<Recordatorio>> = flow {
        delay(retardoMs)
        if (fallarCarga) {
            fallarCarga = false
            throw IOException("Fallo simulado de carga")
        }
        emitAll(datos)
    }

    override suspend fun obtenerRecordatorio(id: Int): Recordatorio? {
        delay(retardoMs / 2)
        return datos.value.firstOrNull { it.id == id }
    }

    override suspend fun guardarRecordatorio(recordatorio: Recordatorio): Recordatorio {
        delay(retardoMs + 600L)
        if (fallarGuardado) {
            fallarGuardado = false
            throw IOException("Fallo simulado de guardado")
        }
        val guardado = recordatorio.copy(id = siguienteId++)
        datos.update { actuales -> listOf(guardado) + actuales }
        return guardado
    }

    // ----- ControlSimulacion -----

    override fun usarDatosDeEjemplo() {
        datos.value = datosDeEjemplo
    }

    override fun usarListaVacia() {
        datos.value = emptyList()
    }

    override fun fallarProximaCarga() {
        fallarCarga = true
    }

    override fun fallarProximoGuardado() {
        fallarGuardado = true
    }
}

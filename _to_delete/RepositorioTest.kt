package com.teclab.recordatorios

import com.teclab.recordatorios.data.RecordatoriosRepositoryEnMemoria
import com.teclab.recordatorios.data.Trabajo
import com.teclab.recordatorios.data.recordatoriosSimulados
import com.teclab.recordatorios.model.Prioridad
import com.teclab.recordatorios.model.Recordatorio
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class RepositorioTest {

    private fun repositorio() = RecordatoriosRepositoryEnMemoria(recordatoriosSimulados(), retardoMs = 0L)

    private val nuevo = Recordatorio(id = 0, titulo = "Nuevo recordatorio", categoria = Trabajo, prioridad = Prioridad.Alta)

    @Test
    fun `guardar asigna un identificador nuevo y el registro aparece primero en el listado`() = runBlocking {
        val repo = repositorio()
        val guardado = repo.guardarRecordatorio(nuevo)
        assertTrue(guardado.id > 7)
        assertEquals(guardado, repo.observarRecordatorios().first().first())
        assertEquals(guardado, repo.obtenerRecordatorio(guardado.id))
    }

    @Test
    fun `obtener un identificador inexistente devuelve null`() = runBlocking {
        assertNull(repositorio().obtenerRecordatorio(999))
    }

    @Test
    fun `la lista vacia simulada emite una lista sin elementos`() = runBlocking {
        val repo = repositorio()
        repo.usarListaVacia()
        assertTrue(repo.observarRecordatorios().first().isEmpty())
    }

    @Test
    fun `el error de carga simulado ocurre una sola vez`() = runBlocking {
        val repo = repositorio()
        repo.fallarProximaCarga()
        try {
            repo.observarRecordatorios().first()
            fail("Debía fallar la primera carga")
        } catch (e: IOException) {
            // esperado
        }
        assertEquals(7, repo.observarRecordatorios().first().size)
    }

    @Test
    fun `el error de guardado simulado ocurre una sola vez`() = runBlocking {
        val repo = repositorio()
        repo.fallarProximoGuardado()
        try {
            repo.guardarRecordatorio(nuevo)
            fail("Debía fallar el primer guardado")
        } catch (e: IOException) {
            // esperado
        }
        assertTrue(repo.guardarRecordatorio(nuevo).id > 0)
    }
}

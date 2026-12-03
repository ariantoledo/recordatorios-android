package com.teclab.recordatorios

import com.teclab.recordatorios.data.Estudio
import com.teclab.recordatorios.data.Trabajo
import com.teclab.recordatorios.data.categorias
import com.teclab.recordatorios.data.filtrarPorEstado
import com.teclab.recordatorios.data.filtrarPorPrioridad
import com.teclab.recordatorios.data.recordatoriosSimulados
import com.teclab.recordatorios.model.Categoria
import com.teclab.recordatorios.model.EstadoRecordatorio
import com.teclab.recordatorios.model.Prioridad
import com.teclab.recordatorios.model.Recordatorio
import com.teclab.recordatorios.model.ResultadoValidacion
import com.teclab.recordatorios.model.Ubicacion
import com.teclab.recordatorios.model.ValidadorRecordatorio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ValidacionTest {

    private val hoy = LocalDate.of(2026, 11, 24)

    private fun base() = Recordatorio(1, "Tarea", Trabajo, Prioridad.Media)

    @Test
    fun `los datos simulados son todos validos`() {
        recordatoriosSimulados(hoy).forEach {
            assertEquals(ResultadoValidacion.Valido, ValidadorRecordatorio.validar(it, categorias, hoy))
        }
    }

    @Test
    fun `el set de categorias no tiene repetidos`() {
        assertEquals(4, categorias.size)
    }

    @Test
    fun `titulo vacio es invalido`() {
        val r = ValidadorRecordatorio.validar(base().copy(titulo = "   "), categorias, hoy)
        assertTrue(r is ResultadoValidacion.Invalido)
    }

    @Test
    fun `titulo demasiado largo es invalido`() {
        val r = ValidadorRecordatorio.validar(base().copy(titulo = "x".repeat(61)), categorias, hoy)
        assertTrue(r is ResultadoValidacion.Invalido)
    }

    @Test
    fun `categoria no permitida es invalida`() {
        val r = ValidadorRecordatorio.validar(
            base().copy(categoria = Categoria("otra", "Otra")), categorias, hoy
        )
        assertTrue(r is ResultadoValidacion.Invalido)
    }

    @Test
    fun `pendiente con fecha pasada es invalido`() {
        val r = ValidadorRecordatorio.validar(
            base().copy(fechaLimite = hoy.minusDays(1)), categorias, hoy
        )
        assertTrue(r is ResultadoValidacion.Invalido)
    }

    @Test
    fun `completado con fecha pasada es valido`() {
        val r = ValidadorRecordatorio.validar(
            base().copy(estado = EstadoRecordatorio.Completado, fechaLimite = hoy.minusDays(1)),
            categorias, hoy
        )
        assertEquals(ResultadoValidacion.Valido, r)
    }

    @Test
    fun `postergado con fecha no futura es invalido`() {
        val r = ValidadorRecordatorio.validar(
            base().copy(estado = EstadoRecordatorio.Postergado(hoy)), categorias, hoy
        )
        assertTrue(r is ResultadoValidacion.Invalido)
    }

    @Test
    fun `ubicacion fuera de rango es invalida`() {
        val r = ValidadorRecordatorio.validar(
            base().copy(ubicacion = Ubicacion("Lugar", 95.0, 0.0)), categorias, hoy
        )
        assertTrue(r is ResultadoValidacion.Invalido)
    }

    @Test
    fun `filtros por estado y prioridad`() {
        val lista = recordatoriosSimulados(hoy)
        assertEquals(2, lista.filtrarPorEstado(EstadoRecordatorio.Completado::class).size)
        assertEquals(1, lista.filtrarPorEstado(EstadoRecordatorio.Postergado::class).size)
        assertEquals(3, lista.filtrarPorPrioridad(Prioridad.Alta).size)
    }

    @Test
    fun `categoria Estudio existe en el set`() {
        assertTrue(Estudio in categorias)
    }
}

package com.teclab.recordatorios

import com.teclab.recordatorios.data.Estudio
import com.teclab.recordatorios.model.Categoria
import com.teclab.recordatorios.model.Prioridad
import com.teclab.recordatorios.model.validarFormulario
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormularioTest {

    private fun validar(
        titulo: String = "Estudiar Kotlin",
        descripcion: String = "",
        categoria: Categoria? = Estudio,
        prioridad: Prioridad? = Prioridad.Media
    ) = validarFormulario(titulo, descripcion, categoria, prioridad)

    @Test
    fun `formulario completo es valido`() {
        assertFalse(validar().hayErrores)
    }

    @Test
    fun `titulo de menos de cuatro caracteres es invalido`() {
        assertNotNull(validar(titulo = "abc").titulo)
    }

    @Test
    fun `los espacios iniciales y finales no cuentan para el titulo`() {
        assertNotNull(validar(titulo = "  ab  ").titulo)
        assertNull(validar(titulo = "  abcd  ").titulo)
    }

    @Test
    fun `descripcion de mas de doscientos caracteres es invalida`() {
        assertNull(validar(descripcion = "x".repeat(200)).descripcion)
        assertNotNull(validar(descripcion = "x".repeat(201)).descripcion)
    }

    @Test
    fun `categoria obligatoria y dentro de las opciones definidas`() {
        assertNotNull(validar(categoria = null).categoria)
        assertNotNull(validar(categoria = Categoria("otra", "Otra")).categoria)
    }

    @Test
    fun `prioridad obligatoria`() {
        assertNotNull(validar(prioridad = null).prioridad)
    }

    @Test
    fun `formulario vacio tiene errores en todos los campos obligatorios`() {
        val errores = validarFormulario("", "", null, null)
        assertTrue(errores.hayErrores)
        assertNotNull(errores.titulo)
        assertNotNull(errores.categoria)
        assertNotNull(errores.prioridad)
        assertNull(errores.descripcion)
    }
}

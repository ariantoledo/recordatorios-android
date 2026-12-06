package com.teclab.recordatorios

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.teclab.recordatorios.data.Hogar
import com.teclab.recordatorios.data.Trabajo
import com.teclab.recordatorios.data.aDominio
import com.teclab.recordatorios.data.aDto
import com.teclab.recordatorios.data.aEntidad
import com.teclab.recordatorios.data.local.RecordatorioEntity
import com.teclab.recordatorios.data.nuevaEntidad
import com.teclab.recordatorios.data.prefs.ClavesPreferencias
import com.teclab.recordatorios.data.prefs.FiltroPrioridad
import com.teclab.recordatorios.data.prefs.OrdenListado
import com.teclab.recordatorios.data.prefs.PreferenciasDataStore
import com.teclab.recordatorios.data.prefs.PreferenciasUsuario
import com.teclab.recordatorios.data.prefs.TemaApp
import com.teclab.recordatorios.data.prefs.aPreferenciasUsuario
import com.teclab.recordatorios.data.remote.RecordatorioDto
import com.teclab.recordatorios.data.remote.ResultadoRemoto
import com.teclab.recordatorios.data.remote.ServidorSimulado
import com.teclab.recordatorios.data.remote.clasificarCodigoHttp
import com.teclab.recordatorios.data.remote.llamarServicio
import com.teclab.recordatorios.model.Categoria
import com.teclab.recordatorios.model.EstadoRecordatorio
import com.teclab.recordatorios.model.Prioridad
import com.teclab.recordatorios.model.Recordatorio
import com.teclab.recordatorios.model.Ubicacion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.LocalDate

class PreferenciasTest {

    @Test
    fun `sin datos guardados se usan los valores predeterminados`() {
        assertEquals(PreferenciasUsuario(), emptyPreferences().aPreferenciasUsuario())
    }

    @Test
    fun `un valor desconocido se reemplaza por el predeterminado`() {
        val guardado = mutablePreferencesOf(
            ClavesPreferencias.TEMA to "FUCSIA",
            ClavesPreferencias.ORDEN to "ALEATORIO",
            ClavesPreferencias.MOSTRAR_COMPLETADOS to false
        )
        val prefs = guardado.aPreferenciasUsuario()
        assertEquals(TemaApp.SISTEMA, prefs.tema)
        assertEquals(OrdenListado.RECIENTES, prefs.orden)
        assertEquals(false, prefs.mostrarCompletados) // el valor válido sí se conserva
    }

    @Test
    fun `los valores validos se transforman en el modelo propio`() {
        val guardado = mutablePreferencesOf(
            ClavesPreferencias.TEMA to "OSCURO",
            ClavesPreferencias.MOSTRAR_COMPLETADOS to false,
            ClavesPreferencias.ORDEN to "TITULO",
            ClavesPreferencias.FILTRO_PRIORIDAD to "ALTA"
        )
        assertEquals(
            PreferenciasUsuario(TemaApp.OSCURO, false, OrdenListado.TITULO, FiltroPrioridad.ALTA),
            guardado.aPreferenciasUsuario()
        )
    }

    @Test
    fun `lo que se escribe en DataStore se lee de nuevo`() = runBlocking {
        val carpeta = File(System.getProperty("java.io.tmpdir"), "ds-test-${System.nanoTime()}").apply { mkdirs() }
        val alcance = CoroutineScope(Dispatchers.IO + Job())
        val store = PreferenceDataStoreFactory.create(scope = alcance) { File(carpeta, "prueba.preferences_pb") }
        val repo = PreferenciasDataStore(store)

        assertEquals(PreferenciasUsuario(), repo.preferencias.first())
        repo.cambiarTema(TemaApp.OSCURO)
        repo.cambiarOrden(OrdenListado.PRIORIDAD)
        repo.cambiarMostrarCompletados(false)
        repo.cambiarFiltroPrioridad(FiltroPrioridad.MEDIA)

        assertEquals(
            PreferenciasUsuario(TemaApp.OSCURO, false, OrdenListado.PRIORIDAD, FiltroPrioridad.MEDIA),
            repo.preferencias.first()
        )
        alcance.cancel()
        carpeta.deleteRecursively()
    }
}

class MapeosTest {

    @Test
    fun `dominio entidad dominio conserva todos los datos`() {
        val original = Recordatorio(
            id = 0,
            titulo = "Turno médico",
            categoria = Hogar,
            prioridad = Prioridad.Alta,
            estado = EstadoRecordatorio.Postergado(LocalDate.of(2026, 12, 20)),
            descripcion = "Llevar estudios",
            fechaLimite = LocalDate.of(2026, 12, 10),
            ubicacion = Ubicacion("Clínica", -37.26, -56.97)
        )
        val entidad = nuevaEntidad(original, "uuid-1", 1_000L)
        val vuelta = entidad.copy(id = 5).aDominio()

        assertEquals(original.copy(id = 5, sync = com.teclab.recordatorios.model.EstadoSync.Pendiente), vuelta)
    }

    @Test
    fun `datos corruptos en la base se reemplazan por valores seguros`() {
        val entidad = RecordatorioEntity(
            id = 1, clientId = "x", titulo = "Algo", categoriaId = "otra", prioridad = 99,
            estado = "ESTADO_RARO", actualizadoEn = 1L
        )
        val dominio = entidad.aDominio()
        assertEquals(Prioridad.Media, dominio.prioridad)
        assertEquals(EstadoRecordatorio.Pendiente, dominio.estado)
        assertEquals(Categoria("otra", "Otra"), dominio.categoria)
    }

    @Test
    fun `entidad dto entidad conserva el contrato del servicio`() {
        val entidad = nuevaEntidad(
            Recordatorio(0, "Pagar luz", Trabajo, Prioridad.Baja, fechaLimite = LocalDate.of(2026, 12, 15)),
            "uuid-2", 2_000L
        )
        val dto = entidad.aDto()
        assertEquals("uuid-2", dto.clientId)
        assertEquals("BAJA", dto.prioridad)
        assertEquals("2026-12-15", dto.fechaLimite)

        val recibido = dto.copy(id = 77).aEntidad(null)
        assertEquals(77L, recibido.remoteId)
        assertEquals("uuid-2", recibido.clientId)
        assertEquals(entidad.fechaLimite, recibido.fechaLimite)
        assertEquals(entidad.prioridad, recibido.prioridad)
    }

    @Test
    fun `fechas invalidas del servicio se ignoran sin fallar`() {
        val dto = RecordatorioDto(
            id = 1, clientId = "c", titulo = "T", categoria = "hogar", prioridad = "ALTA",
            estado = "POSTERGADO", fechaLimite = "no-es-fecha", postergadoHasta = "???", actualizadoEn = 1L
        )
        val dominio = dto.aEntidad(null).aDominio()
        assertEquals(null, dominio.fechaLimite)
        assertEquals(EstadoRecordatorio.Pendiente, dominio.estado)
    }
}

class RemotoTest {

    @Test
    fun `los codigos HTTP se clasifican en la capa de datos`() {
        assertTrue(clasificarCodigoHttp(500, null) is ResultadoRemoto.ErrorServidor)
        assertTrue(clasificarCodigoHttp(503, null) is ResultadoRemoto.ErrorServidor)
        assertTrue(clasificarCodigoHttp(429, null) is ResultadoRemoto.ErrorServidor)
        assertEquals(ResultadoRemoto.Timeout, clasificarCodigoHttp(408, null))
        assertTrue(clasificarCodigoHttp(400, "x") is ResultadoRemoto.SolicitudInvalida)
        assertTrue(clasificarCodigoHttp(404, null) is ResultadoRemoto.SolicitudInvalida)
    }

    @Test
    fun `las excepciones de red se convierten en resultados`() = runBlocking {
        val timeout = llamarServicio<String> { throw SocketTimeoutException("lento") }
        val sinRed = llamarServicio<String> { throw UnknownHostException("sin red") }
        val exito = llamarServicio { Response.success("hola") }
        val vacio = llamarServicio<String> { Response.success(null) }

        assertEquals(ResultadoRemoto.Timeout, timeout)
        assertEquals(ResultadoRemoto.SinConexion, sinRed)
        assertEquals(ResultadoRemoto.Exito("hola"), exito)
        assertEquals(ResultadoRemoto.RespuestaInvalida, vacio)
    }

    @Test
    fun `el servidor simulado conserva sus registros en el archivo`() {
        val archivo = File.createTempFile("servidor", ".json")
        val primero = ServidorSimulado(archivo, latenciaMs = 0L, sembrar = false)
        primero.crear(
            RecordatorioDto(clientId = "a", titulo = "Uno", categoria = "hogar", prioridad = "BAJA", estado = "PENDIENTE", actualizadoEn = 1L)
        )
        val segundo = ServidorSimulado(archivo, latenciaMs = 0L, sembrar = false)
        assertEquals(listOf("Uno"), segundo.listar().map { it.titulo })
        archivo.delete()
    }
}

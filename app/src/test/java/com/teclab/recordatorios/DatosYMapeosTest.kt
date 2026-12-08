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
import com.teclab.recordatorios.data.remote.UbicacionDto
import com.teclab.recordatorios.data.remote.aMapa
import com.teclab.recordatorios.data.remote.aRecordatorioDto
import com.teclab.recordatorios.data.remote.clasificarCodigoFirestore
import com.teclab.recordatorios.data.remote.esReintentable
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.teclab.recordatorios.data.auth.ValidacionCredenciales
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
import java.io.File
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
    fun `lo que se escribe en DataStore se lee de nuevo`() = runBlocking<Unit> {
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
        val entidad = nuevaEntidad(original, "uid-1", "uuid-1", 1_000L)
        val vuelta = entidad.copy(id = 5).aDominio()

        assertEquals("uid-1", entidad.ownerUid)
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
    fun `entidad dto entidad conserva el contrato del servicio y la cuenta`() {
        val entidad = nuevaEntidad(
            Recordatorio(0, "Pagar luz", Trabajo, Prioridad.Baja, fechaLimite = LocalDate.of(2026, 12, 15)),
            "uid-1", "uuid-2", 2_000L
        )
        val dto = entidad.aDto()
        assertEquals("uuid-2", dto.clientId)
        assertEquals("BAJA", dto.prioridad)
        assertEquals("2026-12-15", dto.fechaLimite)

        val recibido = dto.aEntidad("uid-1", null)
        assertEquals("uid-1", recibido.ownerUid)
        assertEquals("uuid-2", recibido.clientId)
        assertEquals(entidad.fechaLimite, recibido.fechaLimite)
        assertEquals(entidad.prioridad, recibido.prioridad)
    }

    @Test
    fun `fechas invalidas del servicio se ignoran sin fallar`() {
        val dto = RecordatorioDto(
            clientId = "c", titulo = "T", categoria = "hogar", prioridad = "ALTA",
            estado = "POSTERGADO", fechaLimite = "no-es-fecha", postergadoHasta = "???", actualizadoEn = 1L
        )
        val dominio = dto.aEntidad("uid-1", null).aDominio()
        assertEquals(null, dominio.fechaLimite)
        assertEquals(EstadoRecordatorio.Pendiente, dominio.estado)
    }
}

class FirestoreTest {

    @Test
    fun `los codigos de Firestore se clasifican en la capa de datos`() {
        assertEquals(ResultadoRemoto.SinConexion, clasificarCodigoFirestore(Code.UNAVAILABLE, null))
        assertEquals(ResultadoRemoto.Timeout, clasificarCodigoFirestore(Code.DEADLINE_EXCEEDED, null))
        assertEquals(ResultadoRemoto.SolicitudInvalida(403, "x"), clasificarCodigoFirestore(Code.PERMISSION_DENIED, "x"))
        assertEquals(ResultadoRemoto.SolicitudInvalida(401, null), clasificarCodigoFirestore(Code.UNAUTHENTICATED, null))
        assertTrue(clasificarCodigoFirestore(Code.INVALID_ARGUMENT, null) is ResultadoRemoto.SolicitudInvalida)
        assertTrue(clasificarCodigoFirestore(Code.RESOURCE_EXHAUSTED, null) is ResultadoRemoto.ErrorServidor)
        assertTrue(clasificarCodigoFirestore(Code.INTERNAL, null) is ResultadoRemoto.ErrorServidor)
    }

    @Test
    fun `solo sin conexion timeout y error de servidor son reintentables`() {
        assertTrue(ResultadoRemoto.SinConexion.esReintentable)
        assertTrue(ResultadoRemoto.Timeout.esReintentable)
        assertTrue(ResultadoRemoto.ErrorServidor(500).esReintentable)
        assertTrue(!ResultadoRemoto.SolicitudInvalida(403, null).esReintentable)
    }

    @Test
    fun `dto mapa dto conserva todos los campos y el id del documento es el clientId`() {
        val dto = RecordatorioDto(
            clientId = "uuid-9", titulo = "Turno", descripcion = "Llevar DNI", categoria = "salud",
            prioridad = "ALTA", estado = "POSTERGADO", fechaLimite = "2026-12-10",
            postergadoHasta = "2026-12-20", ubicacion = UbicacionDto("Clínica", -37.26, -56.97),
            actualizadoEn = 123L
        )
        val mapa = dto.aMapa()
        assertEquals(dto, mapa.aRecordatorioDto("uuid-9"))
    }

    @Test
    fun `un documento al que le faltan campos obligatorios se ignora`() {
        assertEquals(null, mapOf<String, Any?>("titulo" to "Solo titulo").aRecordatorioDto("x"))
    }
}

class CredencialesTest {

    @Test
    fun `el correo se valida antes de enviarlo`() {
        assertTrue(ValidacionCredenciales.errorEmail("") != null)
        assertTrue(ValidacionCredenciales.errorEmail("sin-arroba") != null)
        assertEquals(null, ValidacionCredenciales.errorEmail(" ari@ejemplo.com "))
    }

    @Test
    fun `la contrasena exige un largo minimo`() {
        assertTrue(ValidacionCredenciales.errorContrasena("") != null)
        assertTrue(ValidacionCredenciales.errorContrasena("12345") != null)
        assertEquals(null, ValidacionCredenciales.errorContrasena("123456"))
    }
}

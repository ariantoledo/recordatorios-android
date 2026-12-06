package com.teclab.recordatorios

import com.teclab.recordatorios.data.MotivoFallo
import com.teclab.recordatorios.data.RecordatoriosRepositoryLocalFirst
import com.teclab.recordatorios.data.ResultadoSincronizacion
import com.teclab.recordatorios.data.Hogar
import com.teclab.recordatorios.data.aDto
import com.teclab.recordatorios.data.local.SinTransaccion
import com.teclab.recordatorios.data.local.SyncStatus
import com.teclab.recordatorios.data.prefs.FiltroPrioridad
import com.teclab.recordatorios.data.prefs.OrdenListado
import com.teclab.recordatorios.data.remote.RecordatorioDto
import com.teclab.recordatorios.model.EstadoRecordatorio
import com.teclab.recordatorios.model.EstadoSync
import com.teclab.recordatorios.model.Prioridad
import com.teclab.recordatorios.model.Recordatorio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicLong

/** Pruebas del repositorio local-first con Room (DAO en memoria) y un servicio remoto simulado. */
class RepositorioLocalFirstTest {

    private class Entorno {
        val dao = DaoFalso()
        val api = ApiFalsa()
        val prefs = PreferenciasFalsas()
        private val tiempo = AtomicLong(1_000L)
        private var contador = 0
        val repo = RecordatoriosRepositoryLocalFirst(
            dao = dao,
            api = api,
            preferencias = prefs,
            transacciones = SinTransaccion,
            alcance = CoroutineScope(Job()),
            reloj = { tiempo.addAndGet(1_000L) },
            generarClientId = { "cliente-${++contador}" },
            sincronizarAlCambiar = false // las pruebas disparan la sincronización a mano
        )
    }

    private fun nuevo(titulo: String = "Comprar pan", prioridad: Prioridad = Prioridad.Alta) =
        Recordatorio(id = 0, titulo = titulo, categoria = Hogar, prioridad = prioridad)

    @Test
    fun `crear sin conexion guarda en Room como pendiente y se ve en el listado`() = runBlocking {
        val e = Entorno()
        e.api.excepcion = UnknownHostException("sin red")

        e.repo.guardarRecordatorio(nuevo())
        val resultado = e.repo.sincronizar()

        val lista = e.repo.observarRecordatorios().first()
        assertEquals(1, lista.size)
        assertEquals(EstadoSync.Pendiente, lista.first().sync)
        assertEquals(ResultadoSincronizacion.Fallida(MotivoFallo.SIN_CONEXION), resultado)
        // Estar sin conexión no consume reintentos del registro.
        assertEquals(0, e.dao.actuales.first().intentos)
        assertEquals(SyncStatus.PENDING, e.dao.actuales.first().syncStatus)
    }

    @Test
    fun `al recuperar la conexion se envia una sola vez y la fila pasa a sincronizada`() = runBlocking {
        val e = Entorno()
        e.api.excepcion = UnknownHostException("sin red")
        e.repo.guardarRecordatorio(nuevo())
        e.repo.sincronizar()

        e.api.excepcion = null
        val resultado = e.repo.sincronizar()

        assertEquals(ResultadoSincronizacion.Exitosa(enviados = 1, recibidos = 0), resultado)
        assertEquals(1, e.dao.actuales.size)
        assertEquals(SyncStatus.SYNCED, e.dao.actuales.first().syncStatus)
        assertTrue(e.dao.actuales.first().remoteId != null)
        assertEquals(1, e.api.servidor.listar().size)
    }

    @Test
    fun `varias sincronizaciones simultaneas no duplican la operacion`() = runBlocking {
        val e = Entorno()
        e.repo.guardarRecordatorio(nuevo())
        e.api.retardoMs = 50

        val resultados = coroutineScope {
            (1..6).map { async(Dispatchers.Default) { e.repo.sincronizar() } }.awaitAll()
        }

        assertEquals(1, e.api.servidor.listar().size)
        assertEquals(1, e.dao.actuales.size)
        assertTrue(resultados.any { it == ResultadoSincronizacion.OmitidaEnCurso })
        assertEquals(SyncStatus.SYNCED, e.dao.actuales.first().syncStatus)
    }

    @Test
    fun `reenviar una creacion con el mismo clientId no crea otro registro en el servicio`() {
        val e = Entorno()
        val dto = RecordatorioDto(
            clientId = "uuid-1", titulo = "Algo", categoria = "hogar",
            prioridad = "ALTA", estado = "PENDIENTE", actualizadoEn = 1L
        )
        val (primero, creado1) = e.api.servidor.crear(dto)
        val (segundo, creado2) = e.api.servidor.crear(dto)

        assertTrue(creado1)
        assertTrue(!creado2)
        assertEquals(primero.id, segundo.id)
        assertEquals(1, e.api.servidor.listar().size)
        assertEquals(1, e.api.servidor.duplicadosEvitados.value)
    }

    @Test
    fun `la respuesta perdida se recupera sin duplicar la fila local ni la remota`() = runBlocking {
        val e = Entorno()
        e.repo.guardarRecordatorio(nuevo())
        // El servidor procesó la creación, pero la respuesta nunca llegó a la app.
        val local = e.dao.actuales.first()
        e.api.servidor.crear(local.aDto())

        val resultado = e.repo.sincronizar()

        assertTrue(resultado is ResultadoSincronizacion.Exitosa)
        assertEquals(1, e.dao.actuales.size)
        assertEquals(1, e.api.servidor.listar().size)
        assertEquals(SyncStatus.SYNCED, e.dao.actuales.first().syncStatus)
    }

    @Test
    fun `la sincronizacion incorpora lo remoto nuevo sin duplicar lo existente`() = runBlocking {
        val e = Entorno()
        e.repo.guardarRecordatorio(nuevo())
        e.repo.sincronizar()

        // Otro dispositivo crea un registro en el servicio.
        e.api.servidor.crear(
            RecordatorioDto(
                clientId = "otro-dispositivo", titulo = "Creado en otro lado", categoria = "trabajo",
                prioridad = "MEDIA", estado = "PENDIENTE", actualizadoEn = 5_000L
            )
        )
        val resultado = e.repo.sincronizar()

        assertEquals(ResultadoSincronizacion.Exitosa(enviados = 0, recibidos = 1), resultado)
        assertEquals(2, e.dao.actuales.size)
        // Una nueva sincronización sin cambios no agrega nada.
        e.repo.sincronizar()
        assertEquals(2, e.dao.actuales.size)
    }

    @Test
    fun `un error 400 deja el registro en ERROR y solo se reintenta de forma manual`() = runBlocking {
        val e = Entorno()
        e.api.codigoHttp = 400
        e.repo.guardarRecordatorio(nuevo())

        val fallida = e.repo.sincronizar()
        assertEquals(ResultadoSincronizacion.Fallida(MotivoFallo.SOLICITUD_INVALIDA), fallida)
        assertEquals(SyncStatus.ERROR, e.dao.actuales.first().syncStatus)

        e.api.codigoHttp = null
        e.repo.sincronizar() // automática: no toca los registros en ERROR
        assertEquals(SyncStatus.ERROR, e.dao.actuales.first().syncStatus)

        val manual = e.repo.sincronizar(reintentarErrores = true)
        assertEquals(ResultadoSincronizacion.Exitosa(enviados = 1, recibidos = 0), manual)
        assertEquals(SyncStatus.SYNCED, e.dao.actuales.first().syncStatus)
    }

    @Test
    fun `un error 500 conserva el registro pendiente y tras cinco intentos pasa a ERROR`() = runBlocking {
        val e = Entorno()
        e.api.codigoHttp = 500
        e.repo.guardarRecordatorio(nuevo())

        e.repo.sincronizar()
        assertEquals(1, e.dao.actuales.first().intentos)
        assertEquals(SyncStatus.PENDING, e.dao.actuales.first().syncStatus)

        repeat(4) { e.repo.sincronizar() }
        assertEquals(SyncStatus.ERROR, e.dao.actuales.first().syncStatus)
        assertEquals(1, e.repo.observarRecordatorios().first().size) // los datos locales se conservan
    }

    @Test
    fun `un timeout se informa como recuperable y conserva los datos`() = runBlocking {
        val e = Entorno()
        e.api.excepcion = SocketTimeoutException("lento")
        e.repo.guardarRecordatorio(nuevo())

        val resultado = e.repo.sincronizar()

        assertEquals(ResultadoSincronizacion.Fallida(MotivoFallo.TIMEOUT), resultado)
        assertEquals(1, e.dao.actuales.first().intentos)
        assertEquals(SyncStatus.PENDING, e.dao.actuales.first().syncStatus)
    }

    @Test
    fun `actualizar deja el registro pendiente y luego se actualiza el mismo registro remoto`() = runBlocking {
        val e = Entorno()
        val guardado = e.repo.guardarRecordatorio(nuevo())
        e.repo.sincronizar()

        e.repo.actualizarRecordatorio(guardado.copy(estado = EstadoRecordatorio.Completado))
        assertEquals(SyncStatus.PENDING, e.dao.actuales.first().syncStatus)

        e.repo.sincronizar()
        assertEquals(SyncStatus.SYNCED, e.dao.actuales.first().syncStatus)
        assertEquals(1, e.api.servidor.listar().size)
        assertEquals("COMPLETADO", e.api.servidor.listar().first().estado)
    }

    @Test
    fun `si el registro cambia mientras se envia queda pendiente y se vuelve a enviar`() = runBlocking {
        val e = Entorno()
        val guardado = e.repo.guardarRecordatorio(nuevo())
        e.api.durante = { e.repo.actualizarRecordatorio(guardado.copy(titulo = "Comprar pan y leche")) }

        e.repo.sincronizar()
        e.api.durante = null
        // Se confirmó la creación pero había un cambio nuevo: sigue pendiente.
        assertEquals(SyncStatus.PENDING, e.dao.actuales.first().syncStatus)

        e.repo.sincronizar()
        assertEquals(SyncStatus.SYNCED, e.dao.actuales.first().syncStatus)
        assertEquals(1, e.api.servidor.listar().size)
        assertEquals("Comprar pan y leche", e.api.servidor.listar().first().titulo)
    }

    @Test
    fun `eliminar oculta el registro y la baja se confirma en el servicio`() = runBlocking {
        val e = Entorno()
        val guardado = e.repo.guardarRecordatorio(nuevo())
        e.repo.sincronizar()

        e.repo.eliminarRecordatorio(guardado.id)
        assertTrue(e.repo.observarRecordatorios().first().isEmpty())
        assertEquals(SyncStatus.PENDING_DELETE, e.dao.actuales.first().syncStatus)

        e.repo.sincronizar()
        assertTrue(e.dao.actuales.isEmpty())
        assertTrue(e.api.servidor.listar().isEmpty())
    }

    @Test
    fun `eliminar un registro cuya creacion no se confirmo no deja huerfanos`() = runBlocking {
        val e = Entorno()
        val guardado = e.repo.guardarRecordatorio(nuevo())
        e.repo.eliminarRecordatorio(guardado.id)

        val resultado = e.repo.sincronizar()

        assertTrue(resultado is ResultadoSincronizacion.Exitosa)
        assertTrue(e.dao.actuales.isEmpty())
        assertTrue(e.api.servidor.listar().isEmpty())
    }

    @Test
    fun `el listado aplica el orden y los filtros de las preferencias`() = runBlocking {
        val e = Entorno()
        e.repo.guardarRecordatorio(nuevo("Zeta", Prioridad.Baja))
        e.repo.guardarRecordatorio(nuevo("Alfa", Prioridad.Alta))
        val completado = e.repo.guardarRecordatorio(nuevo("Medio", Prioridad.Media))
        e.repo.actualizarRecordatorio(completado.copy(estado = EstadoRecordatorio.Completado))

        e.prefs.cambiarOrden(OrdenListado.TITULO)
        assertEquals(listOf("Alfa", "Medio", "Zeta"), e.repo.observarRecordatorios().first().map { it.titulo })

        e.prefs.cambiarOrden(OrdenListado.PRIORIDAD)
        assertEquals("Alfa", e.repo.observarRecordatorios().first().first().titulo)

        e.prefs.cambiarMostrarCompletados(false)
        assertEquals(2, e.repo.observarRecordatorios().first().size)

        e.prefs.cambiarMostrarCompletados(true)
        e.prefs.cambiarFiltroPrioridad(FiltroPrioridad.BAJA)
        assertEquals(listOf("Zeta"), e.repo.observarRecordatorios().first().map { it.titulo })
    }

    @Test
    fun `los datos de ejemplo no se duplican y la lista vacia oculta todo`() = runBlocking {
        val e = Entorno()
        e.repo.usarDatosDeEjemplo()
        e.repo.usarDatosDeEjemplo()
        assertEquals(7, e.repo.observarRecordatorios().first().size)

        e.repo.usarListaVacia()
        assertTrue(e.repo.observarRecordatorios().first().isEmpty())
        e.repo.usarDatosDeEjemplo() // se pueden recuperar aunque la baja no se haya confirmado
        assertEquals(7, e.repo.observarRecordatorios().first().size)
    }
}

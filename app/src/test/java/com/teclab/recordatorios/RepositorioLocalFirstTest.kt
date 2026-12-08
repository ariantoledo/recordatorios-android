package com.teclab.recordatorios

import com.teclab.recordatorios.data.Hogar
import com.teclab.recordatorios.data.MotivoFallo
import com.teclab.recordatorios.data.RecordatoriosRepositoryLocalFirst
import com.teclab.recordatorios.data.aDto
import com.teclab.recordatorios.data.ResultadoPruebaAcceso
import com.teclab.recordatorios.data.ResultadoSincronizacion
import com.teclab.recordatorios.data.local.SinTransaccion
import com.teclab.recordatorios.data.local.SyncStatus
import com.teclab.recordatorios.data.prefs.FiltroPrioridad
import com.teclab.recordatorios.data.prefs.OrdenListado
import com.teclab.recordatorios.data.remote.RecordatorioDto
import com.teclab.recordatorios.data.remote.ResultadoRemoto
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicLong

/** Pruebas del repositorio local-first con Room (DAO en memoria) y un servicio remoto con reglas por cuenta. */
class RepositorioLocalFirstTest {

    private class Entorno(
        val dao: DaoFalso = DaoFalso(),
        val remota: FuenteRemotaFalsa = FuenteRemotaFalsa("uid-A"),
        uidInicial: String? = "uid-A"
    ) {
        val uid = MutableStateFlow(uidInicial)
        val prefs = PreferenciasFalsas()
        private val tiempo = AtomicLong(1_000L)
        private var contador = 0
        val repo = RecordatoriosRepositoryLocalFirst(
            dao = dao,
            remota = remota,
            preferencias = prefs,
            transacciones = SinTransaccion,
            alcance = CoroutineScope(Job()),
            uidActual = uid,
            reloj = { tiempo.addAndGet(1_000L) },
            generarClientId = { "cliente-${++contador}" },
            sincronizarAlCambiar = false // las pruebas disparan la sincronización a mano
        )

        /** Cambia de cuenta: el servicio autentica a la nueva y la app pasa a usar su uid. */
        fun iniciarSesionComo(nuevo: String?) {
            remota.uidAutenticado = nuevo
            uid.value = nuevo
        }
    }

    private fun nuevo(titulo: String = "Comprar pan", prioridad: Prioridad = Prioridad.Alta) =
        Recordatorio(id = 0, titulo = titulo, categoria = Hogar, prioridad = prioridad)

    private fun dtoRemoto(clientId: String, titulo: String, actualizadoEn: Long) = RecordatorioDto(
        clientId = clientId, titulo = titulo, categoria = "hogar",
        prioridad = "MEDIA", estado = "PENDIENTE", actualizadoEn = actualizadoEn
    )

    // ---------- Escenarios de sincronización ----------

    @Test
    fun `crear sin conexion guarda en Room como pendiente y se ve en el listado`() = runBlocking {
        val e = Entorno()
        e.remota.fallo = ResultadoRemoto.SinConexion

        e.repo.guardarRecordatorio(nuevo())
        val resultado = e.repo.sincronizar()

        val lista = e.repo.observarRecordatorios().first()
        assertEquals(1, lista.size)
        assertEquals(EstadoSync.Pendiente, lista.first().sync)
        assertEquals(ResultadoSincronizacion.Fallida(MotivoFallo.SIN_CONEXION), resultado)
        // Estar sin conexión no consume reintentos del registro.
        assertEquals(0, e.dao.actuales.first().intentos)
        assertEquals(SyncStatus.PENDING, e.dao.actuales.first().syncStatus)
        assertTrue(e.remota.documentos("uid-A").isEmpty())
    }

    @Test
    fun `al recuperar la conexion se envia una sola vez y el documento usa el clientId`() = runBlocking {
        val e = Entorno()
        e.remota.fallo = ResultadoRemoto.SinConexion
        e.repo.guardarRecordatorio(nuevo())
        e.repo.sincronizar()

        e.remota.fallo = null
        val resultado = e.repo.sincronizar()

        assertEquals(ResultadoSincronizacion.Exitosa(enviados = 1, recibidos = 0), resultado)
        assertEquals(1, e.dao.actuales.size)
        assertEquals(SyncStatus.SYNCED, e.dao.actuales.first().syncStatus)
        assertEquals(listOf("cliente-1"), e.remota.documentos("uid-A").map { it.clientId })
    }

    @Test
    fun `varias sincronizaciones simultaneas no duplican la operacion`() = runBlocking {
        val e = Entorno()
        e.repo.guardarRecordatorio(nuevo())
        e.remota.retardoMs = 50

        val resultados = coroutineScope {
            (1..6).map { async(Dispatchers.Default) { e.repo.sincronizar() } }.awaitAll()
        }

        assertEquals(1, e.remota.escrituras)
        assertEquals(1, e.remota.documentos("uid-A").size)
        assertEquals(1, e.dao.actuales.size)
        assertTrue(resultados.any { it == ResultadoSincronizacion.OmitidaEnCurso })
        assertEquals(SyncStatus.SYNCED, e.dao.actuales.first().syncStatus)
    }

    @Test
    fun `reintentar una escritura ya aplicada no crea otro documento ni otra fila`() = runBlocking {
        val e = Entorno()
        e.repo.guardarRecordatorio(nuevo())
        // El servicio aplicó la escritura, pero la confirmación nunca llegó a la app.
        val local = e.dao.actuales.first()
        e.remota.guardar("uid-A", local.aDto())

        val resultado = e.repo.sincronizar()

        assertTrue(resultado is ResultadoSincronizacion.Exitosa)
        assertEquals(1, e.dao.actuales.size)
        assertEquals(1, e.remota.documentos("uid-A").size)
        assertEquals(SyncStatus.SYNCED, e.dao.actuales.first().syncStatus)
    }

    @Test
    fun `lo creado en otro dispositivo se incorpora una sola vez`() = runBlocking {
        val e = Entorno()
        e.repo.guardarRecordatorio(nuevo())
        e.repo.sincronizar()

        e.remota.escribirDesdeOtroDispositivo("uid-A", dtoRemoto("otro-dispositivo", "Creado en otro lado", 5_000L))
        val resultado = e.repo.sincronizar()

        assertEquals(ResultadoSincronizacion.Exitosa(enviados = 0, recibidos = 1), resultado)
        assertEquals(2, e.dao.actuales.size)
        e.repo.sincronizar() // sin cambios: no agrega nada
        assertEquals(2, e.dao.actuales.size)
    }

    @Test
    fun `un dispositivo nuevo recupera los datos de la cuenta`() = runBlocking {
        val e1 = Entorno()
        e1.repo.guardarRecordatorio(nuevo("Uno"))
        e1.repo.guardarRecordatorio(nuevo("Dos"))
        e1.repo.sincronizar()

        // Segundo dispositivo: base local vacía, misma cuenta, mismo servicio.
        val e2 = Entorno(dao = DaoFalso(), remota = e1.remota)
        e2.repo.sincronizar()

        assertEquals(setOf("Uno", "Dos"), e2.repo.observarRecordatorios().first().map { it.titulo }.toSet())
    }

    @Test
    fun `lo eliminado desde otro dispositivo desaparece de la copia local sincronizada`() = runBlocking {
        val e = Entorno()
        e.repo.guardarRecordatorio(nuevo())
        e.repo.sincronizar()

        e.remota.eliminar("uid-A", "cliente-1")
        e.repo.sincronizar()

        assertTrue(e.dao.actuales.isEmpty())
    }

    @Test
    fun `con el servicio caido el cambio local pendiente se conserva`() = runBlocking {
        val e = Entorno()
        val guardado = e.repo.guardarRecordatorio(nuevo("Original"))
        e.repo.sincronizar()

        e.repo.actualizarRecordatorio(guardado.copy(titulo = "Editado sin conexion"))
        e.remota.escribirDesdeOtroDispositivo("uid-A", dtoRemoto("cliente-1", "Version remota", 999_999_999L))
        e.remota.fallo = ResultadoRemoto.SinConexion
        e.repo.sincronizar()

        assertEquals("Editado sin conexion", e.repo.observarRecordatorios().first().first().titulo)
        assertEquals(EstadoSync.Pendiente, e.repo.observarRecordatorios().first().first().sync)
    }

    @Test
    fun `un rechazo 400 deja el registro en ERROR y solo se reintenta de forma manual`() = runBlocking {
        val e = Entorno()
        e.remota.fallo = ResultadoRemoto.SolicitudInvalida(400, "dato inválido")
        e.repo.guardarRecordatorio(nuevo())

        val fallida = e.repo.sincronizar()
        assertEquals(ResultadoSincronizacion.Fallida(MotivoFallo.SOLICITUD_INVALIDA), fallida)
        assertEquals(SyncStatus.ERROR, e.dao.actuales.first().syncStatus)

        e.remota.fallo = null
        e.repo.sincronizar() // automática: no toca los registros en ERROR
        assertEquals(SyncStatus.ERROR, e.dao.actuales.first().syncStatus)

        val manual = e.repo.sincronizar(reintentarErrores = true)
        assertEquals(ResultadoSincronizacion.Exitosa(enviados = 1, recibidos = 0), manual)
        assertEquals(SyncStatus.SYNCED, e.dao.actuales.first().syncStatus)
    }

    @Test
    fun `un error 500 conserva el registro pendiente y tras cinco intentos pasa a ERROR`() = runBlocking {
        val e = Entorno()
        e.remota.fallo = ResultadoRemoto.ErrorServidor(500)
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
        e.remota.fallo = ResultadoRemoto.Timeout
        e.repo.guardarRecordatorio(nuevo())

        val resultado = e.repo.sincronizar()

        assertEquals(ResultadoSincronizacion.Fallida(MotivoFallo.TIMEOUT), resultado)
        assertEquals(1, e.dao.actuales.first().intentos)
        assertEquals(SyncStatus.PENDING, e.dao.actuales.first().syncStatus)
    }

    @Test
    fun `modificar deja el registro pendiente y luego actualiza el mismo documento`() = runBlocking {
        val e = Entorno()
        val guardado = e.repo.guardarRecordatorio(nuevo())
        e.repo.sincronizar()

        e.repo.actualizarRecordatorio(guardado.copy(estado = EstadoRecordatorio.Completado))
        assertEquals(SyncStatus.PENDING, e.dao.actuales.first().syncStatus)

        e.repo.sincronizar()
        assertEquals(SyncStatus.SYNCED, e.dao.actuales.first().syncStatus)
        assertEquals(1, e.remota.documentos("uid-A").size)
        assertEquals("COMPLETADO", e.remota.documentos("uid-A").first().estado)
    }

    @Test
    fun `si el registro cambia mientras se envia queda pendiente y se vuelve a enviar`() = runBlocking {
        val e = Entorno()
        val guardado = e.repo.guardarRecordatorio(nuevo())
        e.remota.durante = { e.repo.actualizarRecordatorio(guardado.copy(titulo = "Comprar pan y leche")) }

        e.repo.sincronizar()
        e.remota.durante = null
        assertEquals(SyncStatus.PENDING, e.dao.actuales.first().syncStatus)

        e.repo.sincronizar()
        assertEquals(SyncStatus.SYNCED, e.dao.actuales.first().syncStatus)
        assertEquals(1, e.remota.documentos("uid-A").size)
        assertEquals("Comprar pan y leche", e.remota.documentos("uid-A").first().titulo)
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
        assertTrue(e.remota.documentos("uid-A").isEmpty())
    }

    @Test
    fun `eliminar un registro cuya creacion no se confirmo no deja huerfanos`() = runBlocking {
        val e = Entorno()
        val guardado = e.repo.guardarRecordatorio(nuevo())
        e.repo.eliminarRecordatorio(guardado.id)

        val resultado = e.repo.sincronizar()

        assertTrue(resultado is ResultadoSincronizacion.Exitosa)
        assertTrue(e.dao.actuales.isEmpty())
        assertTrue(e.remota.documentos("uid-A").isEmpty())
    }

    // ---------- Cuentas, aislamiento y seguridad ----------

    @Test
    fun `cada cuenta ve solo sus recordatorios en el mismo dispositivo`() = runBlocking {
        val e = Entorno()
        e.repo.guardarRecordatorio(nuevo("De la cuenta A"))
        e.repo.sincronizar()

        e.iniciarSesionComo("uid-B")
        assertTrue(e.repo.observarRecordatorios().first().isEmpty())
        e.repo.guardarRecordatorio(nuevo("De la cuenta B"))
        e.repo.sincronizar()
        assertEquals(listOf("De la cuenta B"), e.repo.observarRecordatorios().first().map { it.titulo })

        e.iniciarSesionComo("uid-A")
        assertEquals(listOf("De la cuenta A"), e.repo.observarRecordatorios().first().map { it.titulo })
        // En el servicio cada cuenta tiene sus propios documentos.
        assertEquals(1, e.remota.documentos("uid-A").size)
        assertEquals(1, e.remota.documentos("uid-B").size)
    }

    @Test
    fun `al cerrar sesion se borra la copia sincronizada y se conserva lo pendiente`() = runBlocking {
        val e = Entorno()
        e.repo.guardarRecordatorio(nuevo("Sincronizado"))
        e.repo.sincronizar()
        e.remota.fallo = ResultadoRemoto.SinConexion
        e.repo.guardarRecordatorio(nuevo("Pendiente"))
        e.repo.sincronizar()

        e.repo.alCerrarSesion("uid-A")
        e.iniciarSesionComo(null)

        // Sin sesión no se ve nada, y la otra cuenta tampoco ve datos de A.
        assertTrue(e.repo.observarRecordatorios().first().isEmpty())
        assertEquals(listOf("Pendiente"), e.dao.deCuenta("uid-A").map { it.titulo })
        e.remota.fallo = null
        e.iniciarSesionComo("uid-B")
        assertTrue(e.repo.observarRecordatorios().first().isEmpty())
        e.repo.sincronizar()
        assertTrue(e.repo.observarRecordatorios().first().isEmpty())

        // Al volver A, recupera lo sincronizado desde la nube y envía lo pendiente.
        e.iniciarSesionComo("uid-A")
        e.repo.sincronizar()
        assertEquals(setOf("Sincronizado", "Pendiente"), e.repo.observarRecordatorios().first().map { it.titulo }.toSet())
    }

    @Test
    fun `una cuenta no puede leer los datos de otra y el servicio responde 403`() = runBlocking {
        val e = Entorno()
        e.remota.escribirDesdeOtroDispositivo("uid-B", dtoRemoto("secreto", "Dato privado de B", 1L))

        val resultado = e.repo.probarAccesoAjeno("uid-B")

        assertEquals(ResultadoPruebaAcceso.Denegado(403), resultado)
    }

    @Test
    fun `la prueba de acceso a la propia cuenta si es permitida`() = runBlocking {
        val e = Entorno()
        e.repo.guardarRecordatorio(nuevo())
        e.repo.sincronizar()

        assertEquals(ResultadoPruebaAcceso.Permitido(1), e.repo.probarAccesoAjeno("uid-A"))
    }

    @Test
    fun `la prueba de acceso sin conexion no concluye`() = runBlocking {
        val e = Entorno()
        e.remota.fallo = ResultadoRemoto.SinConexion
        assertEquals(
            ResultadoPruebaAcceso.NoConcluyente(MotivoFallo.SIN_CONEXION),
            e.repo.probarAccesoAjeno("uid-B")
        )
    }

    @Test
    fun `sincronizar sin sesion no hace nada y lo informa`() = runBlocking {
        val e = Entorno(uidInicial = null, remota = FuenteRemotaFalsa(null))
        assertEquals(ResultadoSincronizacion.Fallida(MotivoFallo.SIN_SESION), e.repo.sincronizar())
    }

    @Test
    fun `una sesion no reconocida por el servicio no consume intentos ni marca error`() = runBlocking {
        val e = Entorno()
        e.repo.guardarRecordatorio(nuevo())
        e.remota.fallo = ResultadoRemoto.SolicitudInvalida(401, "sesión inválida")

        val resultado = e.repo.sincronizar()

        assertEquals(ResultadoSincronizacion.Fallida(MotivoFallo.SIN_SESION), resultado)
        assertEquals(0, e.dao.actuales.first().intentos)
        assertEquals(SyncStatus.PENDING, e.dao.actuales.first().syncStatus)
    }

    // ---------- Preferencias y datos de ejemplo ----------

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

package com.teclab.recordatorios.data.remote

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Condición de red que se quiere simular al hablar con el servidor. */
enum class ModoServidor(val etiqueta: String) {
    NORMAL("Normal (servicio disponible)"),
    SIN_CONEXION("Sin conexión"),
    ERROR_SERVIDOR("Error del servidor (500)"),
    TIMEOUT("Timeout (sin respuesta)"),
    SOLICITUD_INVALIDA("Solicitud inválida (400)")
}

/** Controles que la pantalla de ajustes usa para provocar cada situación de red. */
interface ControlRed {
    val modo: StateFlow<ModoServidor>
    val peticiones: StateFlow<Int>
    val duplicadosEvitados: StateFlow<Int>
    fun cambiarModo(modo: ModoServidor)
}

/**
 * Servicio remoto simulado para poder probar la app sin depender de un servidor externo.
 * Mantiene sus registros en un archivo JSON (como haría un servidor real) y respeta el contrato
 * de RecordatoriosApi, incluida la idempotencia por clientId.
 */
class ServidorSimulado(
    private val archivo: File?,
    val latenciaMs: Long = 600L,
    private val sembrar: Boolean = true
) : ControlRed {

    private val _modo = MutableStateFlow(ModoServidor.NORMAL)
    override val modo: StateFlow<ModoServidor> = _modo.asStateFlow()

    private val _peticiones = MutableStateFlow(0)
    override val peticiones: StateFlow<Int> = _peticiones.asStateFlow()

    private val _duplicados = MutableStateFlow(0)
    override val duplicadosEvitados: StateFlow<Int> = _duplicados.asStateFlow()

    private val registros = LinkedHashMap<Long, RecordatorioDto>()
    private var siguienteId = 1L

    init {
        cargar()
    }

    override fun cambiarModo(modo: ModoServidor) {
        _modo.value = modo
    }

    fun registrarPeticion() {
        _peticiones.update { it + 1 }
    }

    @Synchronized
    fun listar(): List<RecordatorioDto> = registros.values.toList()

    /** Devuelve el registro y si fue creado ahora (false = ya existía ese clientId). */
    @Synchronized
    fun crear(dto: RecordatorioDto): Pair<RecordatorioDto, Boolean> {
        val existente = registros.values.firstOrNull { it.clientId == dto.clientId }
        if (existente != null) {
            _duplicados.update { it + 1 }
            return existente to false
        }
        val nuevo = dto.copy(id = siguienteId++)
        registros[nuevo.id!!] = nuevo
        guardar()
        return nuevo to true
    }

    @Synchronized
    fun actualizar(id: Long, dto: RecordatorioDto): RecordatorioDto? {
        if (id !in registros) return null
        val actualizado = dto.copy(id = id)
        registros[id] = actualizado
        guardar()
        return actualizado
    }

    @Synchronized
    fun eliminar(id: Long): Boolean {
        val existia = registros.remove(id) != null
        if (existia) guardar()
        return existia
    }

    @Synchronized
    fun eliminarPorClientId(clientId: String): Boolean {
        val id = registros.values.firstOrNull { it.clientId == clientId }?.id ?: return false
        return eliminar(id)
    }

    // ----- Persistencia del servidor simulado -----

    private fun cargar() {
        val datos = runCatching {
            archivo?.takeIf { it.exists() }?.readText()?.let {
                JsonRed.decodeFromString(ListSerializer(RecordatorioDto.serializer()), it)
            }
        }.getOrNull()

        val iniciales = datos ?: (if (sembrar) registrosIniciales() else emptyList())
        iniciales.forEach { registros[it.id!!] = it }
        siguienteId = (registros.keys.maxOrNull() ?: 0L) + 1
        if (datos == null) guardar()
    }

    private fun guardar() {
        runCatching {
            archivo?.writeText(JsonRed.encodeToString(ListSerializer(RecordatorioDto.serializer()), registros.values.toList()))
        }
    }

    /** Datos que ya existen en el servicio la primera vez que se abre la aplicación. */
    private fun registrosIniciales(): List<RecordatorioDto> {
        val ahora = System.currentTimeMillis()
        return listOf(
            RecordatorioDto(
                id = 1, clientId = "remoto-1", titulo = "Renovar licencia de conducir",
                descripcion = "Llevar DNI y certificado de salud.", categoria = "hogar",
                prioridad = "ALTA", estado = "PENDIENTE", actualizadoEn = ahora - 3_000
            ),
            RecordatorioDto(
                id = 2, clientId = "remoto-2", titulo = "Enviar avance del proyecto final",
                categoria = "estudio", prioridad = "MEDIA", estado = "PENDIENTE",
                actualizadoEn = ahora - 2_000
            ),
            RecordatorioDto(
                id = 3, clientId = "remoto-3", titulo = "Chequeo médico anual",
                categoria = "salud", prioridad = "BAJA", estado = "COMPLETADO",
                actualizadoEn = ahora - 1_000
            )
        )
    }
}

/**
 * Interceptor de OkHttp que atiende las peticiones con el servidor simulado en lugar de salir a la
 * red. Respeta la conectividad real del dispositivo (modo avión = sin conexión) y el modo elegido.
 */
class InterceptorServidorSimulado(
    private val servidor: ServidorSimulado,
    private val hayConexion: () -> Boolean
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val peticion = chain.request()
        servidor.registrarPeticion()
        Thread.sleep(servidor.latenciaMs) // simula la latencia de la red

        if (!hayConexion()) throw UnknownHostException("Sin conexión a internet")

        when (servidor.modo.value) {
            ModoServidor.SIN_CONEXION -> throw UnknownHostException("Sin conexión (simulada)")
            ModoServidor.TIMEOUT -> {
                Thread.sleep(1_500)
                throw SocketTimeoutException("Timeout simulado")
            }
            ModoServidor.ERROR_SERVIDOR -> return respuesta(peticion, 500, "Internal Server Error", """{"error":"Error interno simulado"}""")
            ModoServidor.SOLICITUD_INVALIDA -> return respuesta(peticion, 400, "Bad Request", """{"error":"Solicitud inválida simulada"}""")
            ModoServidor.NORMAL -> Unit
        }
        return atender(peticion)
    }

    private fun atender(peticion: Request): Response {
        val segmentos = peticion.url.pathSegments.filter { it.isNotEmpty() }
        val posicion = segmentos.indexOf("recordatorios")
        if (posicion < 0) return respuesta(peticion, 404, "Not Found", """{"error":"Ruta inexistente"}""")
        val id = segmentos.getOrNull(posicion + 1)?.toLongOrNull()

        return when (peticion.method) {
            "GET" -> respuesta(
                peticion, 200, "OK",
                JsonRed.encodeToString(ListSerializer(RecordatorioDto.serializer()), servidor.listar())
            )

            "POST" -> {
                val dto = leerCuerpo(peticion) ?: return respuesta(peticion, 400, "Bad Request", """{"error":"Cuerpo inválido"}""")
                val (guardado, creado) = servidor.crear(dto)
                respuesta(
                    peticion, if (creado) 201 else 200, if (creado) "Created" else "OK",
                    JsonRed.encodeToString(RecordatorioDto.serializer(), guardado)
                )
            }

            "PUT" -> {
                val dto = leerCuerpo(peticion)
                if (id == null || dto == null) {
                    respuesta(peticion, 400, "Bad Request", """{"error":"Solicitud inválida"}""")
                } else {
                    val actualizado = servidor.actualizar(id, dto)
                    if (actualizado == null) respuesta(peticion, 404, "Not Found", """{"error":"No existe"}""")
                    else respuesta(peticion, 200, "OK", JsonRed.encodeToString(RecordatorioDto.serializer(), actualizado))
                }
            }

            "DELETE" -> {
                val clientId = peticion.url.queryParameter("clientId")
                val existia = when {
                    id != null -> servidor.eliminar(id)
                    clientId != null -> servidor.eliminarPorClientId(clientId)
                    else -> return respuesta(peticion, 400, "Bad Request", """{"error":"Falta el identificador"}""")
                }
                if (existia) respuesta(peticion, 204, "No Content", "")
                else respuesta(peticion, 404, "Not Found", """{"error":"No existe"}""")
            }

            else -> respuesta(peticion, 405, "Method Not Allowed", """{"error":"Método no permitido"}""")
        }
    }

    private fun leerCuerpo(peticion: Request): RecordatorioDto? = runCatching {
        val buffer = Buffer()
        peticion.body?.writeTo(buffer)
        JsonRed.decodeFromString(RecordatorioDto.serializer(), buffer.readUtf8())
    }.getOrNull()

    private fun respuesta(peticion: Request, codigo: Int, mensaje: String, cuerpo: String): Response =
        Response.Builder()
            .request(peticion)
            .protocol(Protocol.HTTP_1_1)
            .code(codigo)
            .message(mensaje)
            .body(cuerpo.toResponseBody("application/json".toMediaType()))
            .build()
}

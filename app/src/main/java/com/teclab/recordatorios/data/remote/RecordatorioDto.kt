package com.teclab.recordatorios.data.remote

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * DTO: representa el contrato del servicio (JSON). No llega nunca a las funciones componibles:
 * el repositorio lo transforma en entidad (Room) o modelo de dominio mediante funciones de mapeo.
 *
 * - id: identificador que asigna el servicio (null al crear).
 * - clientId: UUID generado por la app; el servicio lo usa para detectar operaciones repetidas.
 * - prioridad: BAJA | MEDIA | ALTA. estado: PENDIENTE | COMPLETADO | POSTERGADO.
 * - fechas en formato ISO (yyyy-MM-dd); actualizadoEn en milisegundos desde 1970.
 */
@Serializable
data class RecordatorioDto(
    val id: Long? = null,
    val clientId: String,
    val titulo: String,
    val descripcion: String? = null,
    val categoria: String,
    val prioridad: String,
    val estado: String,
    val fechaLimite: String? = null,
    val postergadoHasta: String? = null,
    val ubicacion: UbicacionDto? = null,
    val actualizadoEn: Long
)

@Serializable
data class UbicacionDto(
    val nombre: String,
    val latitud: Double,
    val longitud: Double
)

/** Configuración de JSON compartida por Retrofit y el servidor simulado. */
val JsonRed = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

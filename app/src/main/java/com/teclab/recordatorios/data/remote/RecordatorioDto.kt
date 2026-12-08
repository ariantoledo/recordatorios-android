package com.teclab.recordatorios.data.remote

/**
 * DTO: representa el contrato con el servicio remoto (documento de Firestore). No llega nunca a
 * las funciones componibles: el repositorio lo transforma en entidad (Room) o modelo de dominio
 * mediante funciones de mapeo.
 *
 * - clientId: UUID generado por la app. Es también el id del documento en Firestore
 *   (users/{uid}/reminders/{clientId}), por lo que reenviar el mismo recordatorio modifica el
 *   mismo documento y nunca crea una copia.
 * - prioridad: BAJA | MEDIA | ALTA. estado: PENDIENTE | COMPLETADO | POSTERGADO.
 * - fechas en formato ISO (yyyy-MM-dd); actualizadoEn en milisegundos desde 1970.
 */
data class RecordatorioDto(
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

data class UbicacionDto(
    val nombre: String,
    val latitud: Double,
    val longitud: Double
)

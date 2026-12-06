package com.teclab.recordatorios.model

import java.time.LocalDate

/** Categoría de un recordatorio. Al ser data class, dos categorías con los mismos datos son iguales. */
data class Categoria(val id: String, val nombre: String)

/** Etiqueta visual asociada a una categoría (texto corto y color ARGB). */
data class EtiquetaCategoria(val texto: String, val colorArgb: Long)

/** Ubicación opcional a la que se puede asociar un recordatorio. */
data class Ubicacion(
    val nombre: String,
    val latitud: Double,
    val longitud: Double
)

/** Prioridades posibles. El conjunto es cerrado: no se pueden crear otras fuera de este archivo. */
sealed class Prioridad(val etiqueta: String, val nivel: Int) {
    data object Baja : Prioridad("Baja", 1)
    data object Media : Prioridad("Media", 2)
    data object Alta : Prioridad("Alta", 3)
}

/** Estados posibles de un recordatorio. Postergado lleva un dato propio: la nueva fecha. */
sealed interface EstadoRecordatorio {
    val etiqueta: String

    data object Pendiente : EstadoRecordatorio {
        override val etiqueta = "Pendiente"
    }

    data object Completado : EstadoRecordatorio {
        override val etiqueta = "Completado"
    }

    data class Postergado(val hasta: LocalDate) : EstadoRecordatorio {
        override val etiqueta = "Postergado"
    }
}

/** Situación de un recordatorio respecto del servicio remoto. */
enum class EstadoSync(val etiqueta: String) {
    Sincronizado("Sincronizado"),
    Pendiente("Pendiente de sincronizar"),
    Error("Error de sincronización")
}

/**
 * Recordatorio inmutable (todo val). Para "modificarlo" se usa copy().
 * Los atributos opcionales (descripción, fecha límite y ubicación) son nullables.
 */
data class Recordatorio(
    val id: Int,
    val titulo: String,
    val categoria: Categoria,
    val prioridad: Prioridad,
    val estado: EstadoRecordatorio = EstadoRecordatorio.Pendiente,
    val descripcion: String? = null,
    val fechaLimite: LocalDate? = null,
    val ubicacion: Ubicacion? = null,
    val sync: EstadoSync = EstadoSync.Sincronizado
)

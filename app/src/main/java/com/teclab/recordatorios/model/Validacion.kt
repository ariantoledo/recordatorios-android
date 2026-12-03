package com.teclab.recordatorios.model

import java.time.LocalDate

/** Resultado de validar un recordatorio: o es válido o trae la lista de errores encontrados. */
sealed class ResultadoValidacion {
    data object Valido : ResultadoValidacion()
    data class Invalido(val errores: List<String>) : ResultadoValidacion()
}

object ValidadorRecordatorio {

    const val LARGO_MAXIMO_TITULO = 60
    const val LARGO_MAXIMO_DESCRIPCION = 200

    /**
     * Reglas iniciales del producto:
     * 1. El título no puede estar vacío ni superar 60 caracteres.
     * 2. La descripción, si existe, no puede superar 200 caracteres.
     * 3. La categoría debe pertenecer al conjunto de categorías permitidas.
     * 4. Un recordatorio pendiente no puede tener fecha límite anterior a hoy.
     * 5. Un recordatorio postergado debe tener una nueva fecha posterior a hoy.
     * 6. Si hay ubicación, latitud en [-90, 90] y longitud en [-180, 180].
     */
    fun validar(
        recordatorio: Recordatorio,
        categoriasPermitidas: Set<Categoria>,
        hoy: LocalDate = LocalDate.now()
    ): ResultadoValidacion {
        val errores = mutableListOf<String>()

        if (recordatorio.titulo.isBlank()) {
            errores += "El título no puede estar vacío."
        } else if (recordatorio.titulo.length > LARGO_MAXIMO_TITULO) {
            errores += "El título no puede superar $LARGO_MAXIMO_TITULO caracteres."
        }

        recordatorio.descripcion?.let {
            if (it.length > LARGO_MAXIMO_DESCRIPCION) {
                errores += "La descripción no puede superar $LARGO_MAXIMO_DESCRIPCION caracteres."
            }
        }

        if (recordatorio.categoria !in categoriasPermitidas) {
            errores += "La categoría '${recordatorio.categoria.nombre}' no está permitida."
        }

        val fecha = recordatorio.fechaLimite
        if (recordatorio.estado is EstadoRecordatorio.Pendiente && fecha != null && fecha.isBefore(hoy)) {
            errores += "Un recordatorio pendiente no puede tener fecha límite pasada."
        }

        val estado = recordatorio.estado
        if (estado is EstadoRecordatorio.Postergado && !estado.hasta.isAfter(hoy)) {
            errores += "La nueva fecha de un recordatorio postergado debe ser futura."
        }

        recordatorio.ubicacion?.let {
            if (it.latitud !in -90.0..90.0 || it.longitud !in -180.0..180.0) {
                errores += "La ubicación tiene coordenadas fuera de rango."
            }
        }

        return if (errores.isEmpty()) ResultadoValidacion.Valido else ResultadoValidacion.Invalido(errores)
    }
}

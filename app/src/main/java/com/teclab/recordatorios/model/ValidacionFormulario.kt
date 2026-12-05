package com.teclab.recordatorios.model

import com.teclab.recordatorios.data.categorias

const val TITULO_MINIMO = 4
const val TITULO_MAXIMO = ValidadorRecordatorio.LARGO_MAXIMO_TITULO
const val DESCRIPCION_MAXIMA = 200

/** Campos del formulario de creación. */
enum class CampoFormulario { TITULO, DESCRIPCION, CATEGORIA, PRIORIDAD }

/** Mensaje de error por campo (null = el campo es válido). */
data class ErroresFormulario(
    val titulo: String? = null,
    val descripcion: String? = null,
    val categoria: String? = null,
    val prioridad: String? = null
) {
    val hayErrores: Boolean
        get() = titulo != null || descripcion != null || categoria != null || prioridad != null
}

/**
 * Reglas del formulario (Actividad 2):
 * - Título: al menos 4 caracteres después de eliminar espacios iniciales y finales
 *   (y hasta 60, regla conservada de la Actividad 1).
 * - Descripción: hasta 200 caracteres.
 * - Categoría: debe estar seleccionada y pertenecer a las opciones definidas.
 * - Prioridad: debe estar seleccionada.
 */
fun validarFormulario(
    titulo: String,
    descripcion: String,
    categoria: Categoria?,
    prioridad: Prioridad?,
    categoriasPermitidas: Set<Categoria> = categorias
): ErroresFormulario {
    val tituloLimpio = titulo.trim()
    return ErroresFormulario(
        titulo = when {
            tituloLimpio.length < TITULO_MINIMO -> "El título debe tener al menos $TITULO_MINIMO caracteres."
            tituloLimpio.length > TITULO_MAXIMO -> "El título no puede superar $TITULO_MAXIMO caracteres."
            else -> null
        },
        descripcion = if (descripcion.length > DESCRIPCION_MAXIMA) {
            "La descripción no puede superar $DESCRIPCION_MAXIMA caracteres."
        } else null,
        categoria = when {
            categoria == null -> "Seleccioná una categoría."
            categoria !in categoriasPermitidas -> "La categoría seleccionada no es válida."
            else -> null
        },
        prioridad = if (prioridad == null) "Seleccioná una prioridad." else null
    )
}

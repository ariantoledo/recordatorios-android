package com.teclab.recordatorios.data.prefs

enum class TemaApp(val etiqueta: String) {
    SISTEMA("Según el sistema"),
    CLARO("Claro"),
    OSCURO("Oscuro")
}

enum class OrdenListado(val etiqueta: String) {
    RECIENTES("Más recientes primero"),
    PRIORIDAD("Prioridad (alta primero)"),
    TITULO("Título (A-Z)")
}

enum class FiltroPrioridad(val etiqueta: String, val nivel: Int) {
    TODAS("Todas", 0),
    BAJA("Baja", 1),
    MEDIA("Media", 2),
    ALTA("Alta", 3)
}

/** Modelo propio de preferencias: la interfaz nunca ve las claves ni los valores crudos de DataStore. */
data class PreferenciasUsuario(
    val tema: TemaApp = TemaApp.SISTEMA,
    val mostrarCompletados: Boolean = true,
    val orden: OrdenListado = OrdenListado.RECIENTES,
    val filtroPrioridad: FiltroPrioridad = FiltroPrioridad.TODAS
)

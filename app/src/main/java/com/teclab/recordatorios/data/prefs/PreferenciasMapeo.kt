package com.teclab.recordatorios.data.prefs

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/** Claves tipadas de DataStore (un único lugar donde se definen). */
object ClavesPreferencias {
    val TEMA = stringPreferencesKey("tema")
    val MOSTRAR_COMPLETADOS = booleanPreferencesKey("mostrar_completados")
    val ORDEN = stringPreferencesKey("orden")
    val FILTRO_PRIORIDAD = stringPreferencesKey("filtro_prioridad")
}

/** Convierte un texto guardado en un valor del enum; si falta o es desconocido usa el predeterminado. */
inline fun <reified E : Enum<E>> String?.comoEnumOPredeterminado(predeterminado: E): E =
    enumValues<E>().firstOrNull { it.name == this } ?: predeterminado

/** Transforma lo almacenado en el modelo propio, aplicando valores predeterminados ante datos ausentes o inválidos. */
fun Preferences.aPreferenciasUsuario(): PreferenciasUsuario {
    val base = PreferenciasUsuario()
    return PreferenciasUsuario(
        tema = this[ClavesPreferencias.TEMA].comoEnumOPredeterminado(base.tema),
        mostrarCompletados = this[ClavesPreferencias.MOSTRAR_COMPLETADOS] ?: base.mostrarCompletados,
        orden = this[ClavesPreferencias.ORDEN].comoEnumOPredeterminado(base.orden),
        filtroPrioridad = this[ClavesPreferencias.FILTRO_PRIORIDAD].comoEnumOPredeterminado(base.filtroPrioridad)
    )
}

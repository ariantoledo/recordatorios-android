package com.teclab.recordatorios.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

/** Única instancia de DataStore de la aplicación (se declara una sola vez, a nivel de archivo). */
val Context.dataStorePreferencias: DataStore<Preferences> by preferencesDataStore(name = "preferencias_usuario")

interface PreferenciasRepository {
    /** Emite las preferencias actuales y vuelve a emitir cuando cambian. */
    val preferencias: Flow<PreferenciasUsuario>

    // Las modificaciones son funciones suspendidas: no bloquean el hilo principal.
    suspend fun cambiarTema(tema: TemaApp)
    suspend fun cambiarMostrarCompletados(mostrar: Boolean)
    suspend fun cambiarOrden(orden: OrdenListado)
    suspend fun cambiarFiltroPrioridad(filtro: FiltroPrioridad)
}

class PreferenciasDataStore(private val dataStore: DataStore<Preferences>) : PreferenciasRepository {

    override val preferencias: Flow<PreferenciasUsuario> = dataStore.data
        // Error de lectura recuperable: se continúa con los valores predeterminados.
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { it.aPreferenciasUsuario() }
        .distinctUntilChanged()

    override suspend fun cambiarTema(tema: TemaApp) {
        dataStore.edit { it[ClavesPreferencias.TEMA] = tema.name }
    }

    override suspend fun cambiarMostrarCompletados(mostrar: Boolean) {
        dataStore.edit { it[ClavesPreferencias.MOSTRAR_COMPLETADOS] = mostrar }
    }

    override suspend fun cambiarOrden(orden: OrdenListado) {
        dataStore.edit { it[ClavesPreferencias.ORDEN] = orden.name }
    }

    override suspend fun cambiarFiltroPrioridad(filtro: FiltroPrioridad) {
        dataStore.edit { it[ClavesPreferencias.FILTRO_PRIORIDAD] = filtro.name }
    }
}

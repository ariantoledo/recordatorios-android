package com.teclab.recordatorios.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teclab.recordatorios.data.EstadoSincronizacion
import com.teclab.recordatorios.data.RecordatoriosRepository
import com.teclab.recordatorios.data.prefs.FiltroPrioridad
import com.teclab.recordatorios.data.prefs.OrdenListado
import com.teclab.recordatorios.data.prefs.PreferenciasRepository
import com.teclab.recordatorios.data.prefs.PreferenciasUsuario
import com.teclab.recordatorios.data.prefs.TemaApp
import com.teclab.recordatorios.data.remote.ControlRed
import com.teclab.recordatorios.data.remote.ModoServidor
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Estado inmutable de la pantalla de ajustes. */
data class AjustesUiState(
    val preferencias: PreferenciasUsuario = PreferenciasUsuario(),
    val sync: EstadoSincronizacion = EstadoSincronizacion(),
    val servidorSimulado: Boolean = false,
    val modoRed: ModoServidor = ModoServidor.NORMAL,
    val peticiones: Int = 0,
    val duplicadosEvitados: Int = 0
)

class AjustesViewModel(
    private val preferencias: PreferenciasRepository,
    private val repositorio: RecordatoriosRepository,
    private val controlRed: ControlRed?
) : ViewModel() {

    val uiState: StateFlow<AjustesUiState> = combine(
        preferencias.preferencias,
        repositorio.observarEstadoSincronizacion(),
        controlRed?.modo ?: flowOf(ModoServidor.NORMAL),
        controlRed?.peticiones ?: flowOf(0),
        controlRed?.duplicadosEvitados ?: flowOf(0)
    ) { prefs, sync, modo, peticiones, duplicados ->
        AjustesUiState(
            preferencias = prefs,
            sync = sync,
            servidorSimulado = controlRed != null,
            modoRed = modo,
            peticiones = peticiones,
            duplicadosEvitados = duplicados
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        AjustesUiState(servidorSimulado = controlRed != null)
    )

    // ----- Eventos: las preferencias se guardan con funciones suspendidas, fuera del hilo principal -----

    fun onTemaChange(tema: TemaApp) {
        viewModelScope.launch { preferencias.cambiarTema(tema) }
    }

    fun onMostrarCompletadosChange(mostrar: Boolean) {
        viewModelScope.launch { preferencias.cambiarMostrarCompletados(mostrar) }
    }

    fun onOrdenChange(orden: OrdenListado) {
        viewModelScope.launch { preferencias.cambiarOrden(orden) }
    }

    fun onFiltroPrioridadChange(filtro: FiltroPrioridad) {
        viewModelScope.launch { preferencias.cambiarFiltroPrioridad(filtro) }
    }

    fun onSincronizar() {
        viewModelScope.launch { repositorio.sincronizar(reintentarErrores = true) }
    }

    fun onModoRedChange(modo: ModoServidor) {
        controlRed?.cambiarModo(modo)
    }
}

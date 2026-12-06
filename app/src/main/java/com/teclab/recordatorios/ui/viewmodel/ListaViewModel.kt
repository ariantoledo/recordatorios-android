package com.teclab.recordatorios.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teclab.recordatorios.data.ControlSimulacion
import com.teclab.recordatorios.data.EstadoSincronizacion
import com.teclab.recordatorios.data.RecordatoriosRepository
import com.teclab.recordatorios.model.Recordatorio
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Estados mutuamente excluyentes del listado: nunca se muestran contenido, carga y error a la vez. */
sealed interface ListaUiState {
    data object Cargando : ListaUiState
    data object Vacio : ListaUiState
    data class ConDatos(val recordatorios: List<Recordatorio>) : ListaUiState
    data class Error(val mensaje: String) : ListaUiState
}

class ListaViewModel(
    private val repositorio: RecordatoriosRepository,
    private val simulador: ControlSimulacion
) : ViewModel() {

    private val _uiState = MutableStateFlow<ListaUiState>(ListaUiState.Cargando)
    val uiState: StateFlow<ListaUiState> = _uiState.asStateFlow()

    /** Estado de la sincronización (pendientes, errores, resultado) para el banner superior. */
    val estadoSync: StateFlow<EstadoSincronizacion> = repositorio.observarEstadoSincronizacion()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoSincronizacion())

    private var trabajoCarga: Job? = null

    init {
        cargar()
    }

    private fun cargar() {
        trabajoCarga?.cancel()
        _uiState.update { ListaUiState.Cargando }
        trabajoCarga = viewModelScope.launch {
            // La lista sale siempre de Room; si está vacía mientras se sincroniza por primera vez
            // se muestra "cargando" en lugar de un vacío que podría ser engañoso.
            combine(
                repositorio.observarRecordatorios(),
                repositorio.observarEstadoSincronizacion().map { it.enCurso }.distinctUntilChanged()
            ) { lista, sincronizando -> lista to sincronizando }
                .catch { _uiState.update { ListaUiState.Error(MENSAJE_ERROR_CARGA) } }
                .collect { (lista, sincronizando) ->
                    _uiState.update {
                        when {
                            lista.isNotEmpty() -> ListaUiState.ConDatos(lista)
                            sincronizando -> ListaUiState.Cargando
                            else -> ListaUiState.Vacio
                        }
                    }
                }
        }
    }

    // ----- Eventos enviados por la interfaz -----

    fun onReintentar() = cargar()

    fun onSincronizar() {
        viewModelScope.launch { repositorio.sincronizar(reintentarErrores = true) }
    }

    fun onSimularDatos() {
        viewModelScope.launch { simulador.usarDatosDeEjemplo() }
    }

    fun onSimularVacio() {
        viewModelScope.launch { simulador.usarListaVacia() }
    }

    fun onSimularErrorCarga() {
        simulador.fallarProximaCarga()
        cargar()
    }

    fun onSimularErrorGuardado() {
        simulador.fallarProximoGuardado()
    }

    private companion object {
        const val MENSAJE_ERROR_CARGA =
            "No pudimos leer los recordatorios guardados en el dispositivo. Intentá de nuevo."
    }
}

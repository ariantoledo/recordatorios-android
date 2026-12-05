package com.teclab.recordatorios.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teclab.recordatorios.data.ControlSimulacion
import com.teclab.recordatorios.data.RecordatoriosRepository
import com.teclab.recordatorios.model.Recordatorio
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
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

    private var trabajoCarga: Job? = null

    init {
        cargar()
    }

    private fun cargar() {
        trabajoCarga?.cancel()
        _uiState.update { ListaUiState.Cargando }
        trabajoCarga = viewModelScope.launch {
            repositorio.observarRecordatorios()
                .catch { _uiState.update { ListaUiState.Error(MENSAJE_ERROR_CARGA) } }
                .collect { lista ->
                    _uiState.update {
                        if (lista.isEmpty()) ListaUiState.Vacio else ListaUiState.ConDatos(lista)
                    }
                }
        }
    }

    // ----- Eventos enviados por la interfaz -----

    fun onReintentar() = cargar()

    fun onSimularDatos() {
        simulador.usarDatosDeEjemplo()
        cargar()
    }

    fun onSimularVacio() {
        simulador.usarListaVacia()
        cargar()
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
            "No pudimos cargar los recordatorios. Revisá tu conexión e intentá de nuevo."
    }
}

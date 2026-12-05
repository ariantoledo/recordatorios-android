package com.teclab.recordatorios.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teclab.recordatorios.data.RecordatoriosRepository
import com.teclab.recordatorios.model.Recordatorio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface DetalleUiState {
    data object Cargando : DetalleUiState
    data class Encontrado(val recordatorio: Recordatorio) : DetalleUiState
    data object NoEncontrado : DetalleUiState
    data class Error(val mensaje: String) : DetalleUiState
}

/** Recibe solo el identificador y obtiene el registro desde el repositorio. */
class DetalleViewModel(
    private val repositorio: RecordatoriosRepository,
    private val id: Int
) : ViewModel() {

    private val _uiState = MutableStateFlow<DetalleUiState>(DetalleUiState.Cargando)
    val uiState: StateFlow<DetalleUiState> = _uiState.asStateFlow()

    init {
        cargar()
    }

    private fun cargar() {
        _uiState.update { DetalleUiState.Cargando }
        viewModelScope.launch {
            try {
                val recordatorio = repositorio.obtenerRecordatorio(id)
                _uiState.update {
                    if (recordatorio == null) DetalleUiState.NoEncontrado
                    else DetalleUiState.Encontrado(recordatorio)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    DetalleUiState.Error("No pudimos cargar el recordatorio. Intentá de nuevo.")
                }
            }
        }
    }

    fun onReintentar() = cargar()
}

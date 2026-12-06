package com.teclab.recordatorios.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teclab.recordatorios.data.RecordatoriosRepository
import com.teclab.recordatorios.model.EstadoRecordatorio
import com.teclab.recordatorios.model.Recordatorio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface DetalleUiState {
    data object Cargando : DetalleUiState
    data class Encontrado(val recordatorio: Recordatorio) : DetalleUiState
    data object NoEncontrado : DetalleUiState
    data object Eliminado : DetalleUiState
    data class Error(val mensaje: String) : DetalleUiState
}

/** Recibe solo el identificador, observa el registro en Room y permite actualizarlo o eliminarlo. */
class DetalleViewModel(
    private val repositorio: RecordatoriosRepository,
    private val id: Int
) : ViewModel() {

    private val _uiState = MutableStateFlow<DetalleUiState>(DetalleUiState.Cargando)
    val uiState: StateFlow<DetalleUiState> = _uiState.asStateFlow()

    private var trabajoCarga: Job? = null

    init {
        cargar()
    }

    private fun cargar() {
        trabajoCarga?.cancel()
        _uiState.update { DetalleUiState.Cargando }
        trabajoCarga = viewModelScope.launch {
            repositorio.observarRecordatorio(id)
                .catch { _uiState.update { DetalleUiState.Error(MENSAJE_ERROR) } }
                .collect { recordatorio ->
                    _uiState.update { actual ->
                        when {
                            actual is DetalleUiState.Eliminado -> actual
                            recordatorio == null -> DetalleUiState.NoEncontrado
                            else -> DetalleUiState.Encontrado(recordatorio)
                        }
                    }
                }
        }
    }

    fun onReintentar() = cargar()

    /** Actualiza el estado en Room (completado <-> pendiente); la pantalla se entera por Flow. */
    fun onAlternarCompletado() {
        val actual = (_uiState.value as? DetalleUiState.Encontrado)?.recordatorio ?: return
        val nuevoEstado = if (actual.estado is EstadoRecordatorio.Completado) {
            EstadoRecordatorio.Pendiente
        } else {
            EstadoRecordatorio.Completado
        }
        viewModelScope.launch {
            try {
                repositorio.actualizarRecordatorio(actual.copy(estado = nuevoEstado))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { DetalleUiState.Error(MENSAJE_ERROR) }
            }
        }
    }

    fun onEliminar() {
        viewModelScope.launch {
            try {
                repositorio.eliminarRecordatorio(id)
                _uiState.update { DetalleUiState.Eliminado }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { DetalleUiState.Error(MENSAJE_ERROR) }
            }
        }
    }

    private companion object {
        const val MENSAJE_ERROR = "No pudimos acceder al recordatorio guardado. Intentá de nuevo."
    }
}

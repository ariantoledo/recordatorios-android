package com.teclab.recordatorios.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teclab.recordatorios.data.RecordatoriosRepository
import com.teclab.recordatorios.data.categorias
import com.teclab.recordatorios.model.CampoFormulario
import com.teclab.recordatorios.model.Categoria
import com.teclab.recordatorios.model.ErroresFormulario
import com.teclab.recordatorios.model.EstadoRecordatorio
import com.teclab.recordatorios.model.Prioridad
import com.teclab.recordatorios.model.Recordatorio
import com.teclab.recordatorios.model.ResultadoValidacion
import com.teclab.recordatorios.model.ValidadorRecordatorio
import com.teclab.recordatorios.model.validarFormulario
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Estado inmutable del formulario de creación. Cada cambio produce una nueva instancia. */
data class FormularioUiState(
    val titulo: String = "",
    val descripcion: String = "",
    val categoria: Categoria? = null,
    val prioridad: Prioridad? = null,
    val camposTocados: Set<CampoFormulario> = emptySet(),
    val enviando: Boolean = false,
    val guardado: Boolean = false,
    val errorGuardado: String? = null
) {
    /** Errores de todos los campos (la validez se deriva de los valores, no se guarda aparte). */
    val errores: ErroresFormulario
        get() = validarFormulario(titulo, descripcion, categoria, prioridad)

    /** Solo se muestran los errores de campos que la persona ya tocó. */
    val erroresVisibles: ErroresFormulario
        get() = errores.let { e ->
            ErroresFormulario(
                titulo = e.titulo.takeIf { CampoFormulario.TITULO in camposTocados },
                descripcion = e.descripcion.takeIf { CampoFormulario.DESCRIPCION in camposTocados },
                categoria = e.categoria.takeIf { CampoFormulario.CATEGORIA in camposTocados },
                prioridad = e.prioridad.takeIf { CampoFormulario.PRIORIDAD in camposTocados }
            )
        }

    /** El botón Guardar se habilita solo con formulario válido y sin envío en curso. */
    val puedeGuardar: Boolean
        get() = !errores.hayErrores && !enviando && !guardado
}

class CrearViewModel(
    private val repositorio: RecordatoriosRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(FormularioUiState())
    val uiState: StateFlow<FormularioUiState> = _uiState.asStateFlow()

    // ----- Eventos enviados por la interfaz -----

    fun onTituloChange(valor: String) = _uiState.update {
        it.copy(titulo = valor, camposTocados = it.camposTocados + CampoFormulario.TITULO, errorGuardado = null)
    }

    fun onDescripcionChange(valor: String) = _uiState.update {
        it.copy(descripcion = valor, camposTocados = it.camposTocados + CampoFormulario.DESCRIPCION, errorGuardado = null)
    }

    fun onCategoriaChange(valor: Categoria) = _uiState.update {
        it.copy(categoria = valor, camposTocados = it.camposTocados + CampoFormulario.CATEGORIA, errorGuardado = null)
    }

    fun onPrioridadChange(valor: Prioridad) = _uiState.update {
        it.copy(prioridad = valor, camposTocados = it.camposTocados + CampoFormulario.PRIORIDAD, errorGuardado = null)
    }

    fun onCampoTocado(campo: CampoFormulario) = _uiState.update {
        it.copy(camposTocados = it.camposTocados + campo)
    }

    fun onGuardar() {
        val actual = _uiState.value
        if (!actual.puedeGuardar) return // inválido o con un envío en curso

        val categoria = actual.categoria ?: return
        val prioridad = actual.prioridad ?: return
        val nuevo = Recordatorio(
            id = 0, // el repositorio asigna el identificador definitivo
            titulo = actual.titulo.trim(),
            categoria = categoria,
            prioridad = prioridad,
            estado = EstadoRecordatorio.Pendiente,
            descripcion = actual.descripcion.trim().ifBlank { null }
        )

        // Reglas del modelo de la Actividad 1, que se conservan.
        if (ValidadorRecordatorio.validar(nuevo, categorias) is ResultadoValidacion.Invalido) {
            _uiState.update { it.copy(errorGuardado = MENSAJE_ERROR_GUARDADO) }
            return
        }

        _uiState.update { it.copy(enviando = true, errorGuardado = null) }
        viewModelScope.launch {
            try {
                repositorio.guardarRecordatorio(nuevo)
                _uiState.update { it.copy(enviando = false, guardado = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(enviando = false, errorGuardado = MENSAJE_ERROR_GUARDADO) }
            }
        }
    }

    private companion object {
        const val MENSAJE_ERROR_GUARDADO = "No pudimos guardar el recordatorio. Intentá de nuevo."
    }
}

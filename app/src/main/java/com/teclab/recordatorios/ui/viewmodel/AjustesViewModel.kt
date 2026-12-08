package com.teclab.recordatorios.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teclab.recordatorios.data.EstadoSincronizacion
import com.teclab.recordatorios.data.RecordatoriosRepository
import com.teclab.recordatorios.data.ResultadoPruebaAcceso
import com.teclab.recordatorios.data.auth.AuthRepository
import com.teclab.recordatorios.data.auth.EstadoSesion
import com.teclab.recordatorios.ui.components.textoMotivo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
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
    val email: String? = null,
    val uid: String? = null,
    val versionName: String = "",
    val herramientasPrueba: Boolean = false,
    val cerrandoSesion: Boolean = false,
    /** Resultado en texto de la prueba de acceso a datos de otra cuenta (null = aún no se hizo). */
    val resultadoPruebaAcceso: String? = null,
    val probandoAcceso: Boolean = false
)

class AjustesViewModel(
    private val preferencias: PreferenciasRepository,
    private val repositorio: RecordatoriosRepository,
    private val autenticacion: AuthRepository,
    private val controlRed: ControlRed?,
    private val cerrarSesionAccion: suspend () -> Unit,
    private val versionName: String,
    private val herramientasPrueba: Boolean
) : ViewModel() {

    private data class Local(
        val cerrando: Boolean = false,
        val probando: Boolean = false,
        val resultadoPrueba: String? = null
    )

    private val local = MutableStateFlow(Local())

    val uiState: StateFlow<AjustesUiState> = combine(
        preferencias.preferencias,
        repositorio.observarEstadoSincronizacion(),
        controlRed?.modo ?: flowOf(ModoServidor.NORMAL),
        controlRed?.peticiones ?: flowOf(0),
        autenticacion.estado,
        local
    ) { valores ->
        val sesion = valores[4] as EstadoSesion
        val l = valores[5] as Local
        AjustesUiState(
            preferencias = valores[0] as PreferenciasUsuario,
            sync = valores[1] as EstadoSincronizacion,
            servidorSimulado = controlRed != null,
            modoRed = valores[2] as ModoServidor,
            peticiones = valores[3] as Int,
            email = (sesion as? EstadoSesion.Activa)?.email,
            uid = (sesion as? EstadoSesion.Activa)?.uid,
            versionName = versionName,
            herramientasPrueba = herramientasPrueba,
            cerrandoSesion = l.cerrando,
            resultadoPruebaAcceso = l.resultadoPrueba,
            probandoAcceso = l.probando
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        AjustesUiState(servidorSimulado = controlRed != null, versionName = versionName, herramientasPrueba = herramientasPrueba)
    )

    fun onCerrarSesion() {
        if (local.value.cerrando) return
        local.update { it.copy(cerrando = true) }
        viewModelScope.launch {
            try {
                cerrarSesionAccion()
            } finally {
                local.update { it.copy(cerrando = false) }
            }
        }
    }

    /** Prueba de seguridad: la cuenta activa intenta leer los datos de otra. El servicio debe rechazarlo. */
    fun onProbarAccesoAjeno() {
        if (local.value.probando) return
        local.update { it.copy(probando = true, resultadoPrueba = null) }
        viewModelScope.launch {
            val texto = when (val r = repositorio.probarAccesoAjeno(UID_AJENO_DE_PRUEBA)) {
                is ResultadoPruebaAcceso.Denegado ->
                    "Acceso DENEGADO por el servicio (código ${r.codigo}). Las reglas de seguridad funcionan."
                is ResultadoPruebaAcceso.Permitido ->
                    "ATENCIÓN: el servicio permitió leer datos de otra cuenta (${r.registrosVisibles} registros). Revisá las reglas."
                is ResultadoPruebaAcceso.NoConcluyente ->
                    "No se pudo concluir la prueba: ${textoMotivo(r.motivo)}."
            }
            local.update { it.copy(probando = false, resultadoPrueba = texto) }
        }
    }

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

    private companion object {
        /** Identificador de una cuenta que no es la activa: sirve para comprobar el aislamiento de datos. */
        const val UID_AJENO_DE_PRUEBA = "uid-de-otra-cuenta-prueba"
    }
}

package com.teclab.recordatorios.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

/** Consulta el estado de la red y avisa cuando vuelve la conectividad. */
class MonitorConectividad(contexto: Context) {

    private val administrador =
        contexto.applicationContext.getSystemService(ConnectivityManager::class.java)

    fun hayConexion(): Boolean {
        val red = administrador.activeNetwork ?: return false
        val capacidades = administrador.getNetworkCapabilities(red) ?: return false
        return capacidades.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** onAvailable puede dispararse varias veces seguidas; el repositorio evita sincronizaciones simultáneas. */
    fun alRecuperarConexion(accion: () -> Unit) {
        administrador.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                accion()
            }
        })
    }
}

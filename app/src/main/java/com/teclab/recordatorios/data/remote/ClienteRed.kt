package com.teclab.recordatorios.data.remote

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Crea el servicio Retrofit con OkHttp. La URL base es configurable (BuildConfig.API_BASE_URL, que
 * se define en local.properties). Si se entrega un interceptor (servidor simulado) se registra
 * en el cliente; sin él, las peticiones salen a la red real.
 */
fun crearApi(urlBase: String, interceptorSimulado: Interceptor? = null): RecordatoriosApi {
    val cliente = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .apply { if (interceptorSimulado != null) addInterceptor(interceptorSimulado) }
        .build()

    return Retrofit.Builder()
        .baseUrl(urlBase)
        .client(cliente)
        .addConverterFactory(JsonRed.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(RecordatoriosApi::class.java)
}

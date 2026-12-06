package com.teclab.recordatorios.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Interfaz de servicio Retrofit con funciones suspendidas. Devuelve Response para que la capa de
 * datos pueda interpretar los códigos HTTP; las pantallas nunca ven esta interfaz.
 */
interface RecordatoriosApi {

    @GET("recordatorios")
    suspend fun listar(): Response<List<RecordatorioDto>>

    /** Idempotente respecto de clientId: repetir la misma creación no genera otro registro. */
    @POST("recordatorios")
    suspend fun crear(@Body recordatorio: RecordatorioDto): Response<RecordatorioDto>

    @PUT("recordatorios/{id}")
    suspend fun actualizar(
        @Path("id") id: Long,
        @Body recordatorio: RecordatorioDto
    ): Response<RecordatorioDto>

    @DELETE("recordatorios/{id}")
    suspend fun eliminar(@Path("id") id: Long): Response<Unit>

    /** Baja de un registro cuya creación no llegó a confirmarse (se desconoce su id remoto). */
    @DELETE("recordatorios")
    suspend fun eliminarPorClientId(@Query("clientId") clientId: String): Response<Unit>
}

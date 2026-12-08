package com.teclab.recordatorios.data

import com.teclab.recordatorios.data.local.EstadoDb
import com.teclab.recordatorios.data.local.RecordatorioEntity
import com.teclab.recordatorios.data.local.SyncStatus
import com.teclab.recordatorios.data.remote.RecordatorioDto
import com.teclab.recordatorios.data.remote.UbicacionDto
import com.teclab.recordatorios.model.Categoria
import com.teclab.recordatorios.model.EstadoRecordatorio
import com.teclab.recordatorios.model.EstadoSync
import com.teclab.recordatorios.model.Prioridad
import com.teclab.recordatorios.model.Recordatorio
import com.teclab.recordatorios.model.Ubicacion
import java.time.LocalDate

/*
 * Mapeos explícitos entre las tres representaciones:
 *   DTO (contrato del servicio)  <->  Entidad (esquema de Room)  <->  Modelo de dominio (interfaz)
 * Ante datos corruptos o desconocidos se aplican valores seguros en lugar de fallar.
 */

// ---------- Auxiliares ----------

private fun categoriaDesdeId(id: String): Categoria =
    categorias.firstOrNull { it.id == id }
        ?: Categoria(id, id.replaceFirstChar { it.uppercase() })

private fun prioridadDesdeNivel(nivel: Int): Prioridad =
    prioridades.firstOrNull { it.nivel == nivel } ?: Prioridad.Media

private fun prioridadDesdeNombre(nombre: String): Prioridad =
    prioridades.firstOrNull { it.etiqueta.equals(nombre, ignoreCase = true) } ?: Prioridad.Media

private fun diaAFecha(dia: Long?): LocalDate? =
    dia?.let { runCatching { LocalDate.ofEpochDay(it) }.getOrNull() }

private fun textoAFecha(texto: String?): LocalDate? =
    texto?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

private fun estadoDesdeDb(estado: String, postergadoHasta: Long?): EstadoRecordatorio = when (estado) {
    EstadoDb.COMPLETADO -> EstadoRecordatorio.Completado
    EstadoDb.POSTERGADO -> diaAFecha(postergadoHasta)?.let { EstadoRecordatorio.Postergado(it) }
        ?: EstadoRecordatorio.Pendiente
    else -> EstadoRecordatorio.Pendiente
}

// ---------- Entidad -> dominio ----------

fun RecordatorioEntity.aDominio(): Recordatorio = Recordatorio(
    id = id,
    titulo = titulo,
    categoria = categoriaDesdeId(categoriaId),
    prioridad = prioridadDesdeNivel(prioridad),
    estado = estadoDesdeDb(estado, postergadoHasta),
    descripcion = descripcion,
    fechaLimite = diaAFecha(fechaLimite),
    ubicacion = if (ubicacionNombre != null && ubicacionLatitud != null && ubicacionLongitud != null) {
        Ubicacion(ubicacionNombre, ubicacionLatitud, ubicacionLongitud)
    } else null,
    sync = when (syncStatus) {
        SyncStatus.SYNCED -> EstadoSync.Sincronizado
        SyncStatus.ERROR -> EstadoSync.Error
        else -> EstadoSync.Pendiente
    }
)

// ---------- Dominio -> entidad ----------

/** Entidad nueva a partir de un recordatorio creado en la app: queda PENDING hasta confirmarse. */
fun nuevaEntidad(recordatorio: Recordatorio, uid: String, clientId: String, ahora: Long): RecordatorioEntity =
    recordatorio.volcarEn(
        RecordatorioEntity(
            clientId = clientId, ownerUid = uid, titulo = "", categoriaId = "", prioridad = 0, actualizadoEn = ahora
        ),
        ahora
    )

/** Copia los campos del dominio sobre una entidad existente y la marca como pendiente de enviar. */
fun Recordatorio.volcarEn(base: RecordatorioEntity, ahora: Long): RecordatorioEntity {
    val (tipo, hasta) = when (val e = estado) {
        is EstadoRecordatorio.Pendiente -> EstadoDb.PENDIENTE to null
        is EstadoRecordatorio.Completado -> EstadoDb.COMPLETADO to null
        is EstadoRecordatorio.Postergado -> EstadoDb.POSTERGADO to e.hasta.toEpochDay()
    }
    return base.copy(
        titulo = titulo,
        descripcion = descripcion,
        categoriaId = categoria.id,
        prioridad = prioridad.nivel,
        estado = tipo,
        postergadoHasta = hasta,
        fechaLimite = fechaLimite?.toEpochDay(),
        ubicacionNombre = ubicacion?.nombre,
        ubicacionLatitud = ubicacion?.latitud,
        ubicacionLongitud = ubicacion?.longitud,
        syncStatus = SyncStatus.PENDING,
        intentos = 0,
        ultimoError = null,
        actualizadoEn = ahora
    )
}

// ---------- Entidad <-> DTO ----------

fun RecordatorioEntity.aDto(): RecordatorioDto = RecordatorioDto(
    clientId = clientId,
    titulo = titulo,
    descripcion = descripcion,
    categoria = categoriaId,
    prioridad = prioridadDesdeNivel(prioridad).etiqueta.uppercase(),
    estado = estado,
    fechaLimite = diaAFecha(fechaLimite)?.toString(),
    postergadoHasta = diaAFecha(postergadoHasta)?.toString(),
    ubicacion = if (ubicacionNombre != null && ubicacionLatitud != null && ubicacionLongitud != null) {
        UbicacionDto(ubicacionNombre, ubicacionLatitud, ubicacionLongitud)
    } else null,
    actualizadoEn = actualizadoEn
)

/**
 * Transforma lo recibido del servicio en una entidad SYNCED de la cuenta [uid], reutilizando la fila
 * local si existe.
 */
fun RecordatorioDto.aEntidad(uid: String, base: RecordatorioEntity?): RecordatorioEntity {
    val estadoLocal = when (estado) {
        EstadoDb.COMPLETADO, EstadoDb.POSTERGADO -> estado
        else -> EstadoDb.PENDIENTE
    }
    val destino = base ?: RecordatorioEntity(
        clientId = clientId, ownerUid = uid, titulo = "", categoriaId = "", prioridad = 0, actualizadoEn = actualizadoEn
    )
    return destino.copy(
        titulo = titulo,
        descripcion = descripcion,
        categoriaId = categoria,
        prioridad = prioridadDesdeNombre(prioridad).nivel,
        estado = estadoLocal,
        postergadoHasta = textoAFecha(postergadoHasta)?.toEpochDay(),
        fechaLimite = textoAFecha(fechaLimite)?.toEpochDay(),
        ubicacionNombre = ubicacion?.nombre,
        ubicacionLatitud = ubicacion?.latitud,
        ubicacionLongitud = ubicacion?.longitud,
        syncStatus = SyncStatus.SYNCED,
        intentos = 0,
        ultimoError = null,
        actualizadoEn = actualizadoEn
    )
}

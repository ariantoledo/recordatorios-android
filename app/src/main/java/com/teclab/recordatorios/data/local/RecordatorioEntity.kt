package com.teclab.recordatorios.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Valores posibles de la columna sync_status. */
object SyncStatus {
    /** Local y remoto coinciden. */
    const val SYNCED = "SYNCED"

    /** Creación o modificación local todavía no confirmada por el servicio. */
    const val PENDING = "PENDING"

    /** Eliminado localmente (oculto en la interfaz); falta confirmar la baja en el servicio. */
    const val PENDING_DELETE = "PENDING_DELETE"

    /** El servicio rechazó la operación o se agotaron los reintentos. */
    const val ERROR = "ERROR"
}

/** Valores posibles de la columna estado. */
object EstadoDb {
    const val PENDIENTE = "PENDIENTE"
    const val COMPLETADO = "COMPLETADO"
    const val POSTERGADO = "POSTERGADO"
}

/**
 * Entidad de Room: responde al esquema de la tabla y no se usa fuera de la capa de datos.
 *
 * - id: identificador local estable (clave primaria autogenerada).
 * - clientId: UUID único generado en el dispositivo; el servicio lo usa para no duplicar
 *   una operación que se envía más de una vez (idempotencia).
 * - ownerUid: uid de la cuenta (Firebase Authentication) dueña del registro. Toda consulta filtra
 *   por este valor, de modo que una cuenta nunca ve los registros de otra en el mismo dispositivo.
 * - remoteId: columna heredada de la versión 3 (ya no se usa: en Firestore el documento se identifica
 *   con el clientId). Se conserva para no reconstruir la tabla en la migración.
 * - actualizadoEn: marca de tiempo local; sirve de "versión" para saber si el registro cambió
 *   mientras se estaba sincronizando.
 */
@Entity(
    tableName = "recordatorios",
    indices = [Index(value = ["client_id"], unique = true)]
)
data class RecordatorioEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "client_id") val clientId: String,
    @ColumnInfo(name = "owner_uid", defaultValue = "''") val ownerUid: String = "",
    @ColumnInfo(name = "remote_id") val remoteId: Long? = null,
    val titulo: String,
    val descripcion: String? = null,
    @ColumnInfo(name = "categoria_id") val categoriaId: String,
    val prioridad: Int,
    val estado: String = EstadoDb.PENDIENTE,
    @ColumnInfo(name = "postergado_hasta") val postergadoHasta: Long? = null,
    @ColumnInfo(name = "fecha_limite") val fechaLimite: Long? = null,
    @ColumnInfo(name = "ubicacion_nombre") val ubicacionNombre: String? = null,
    @ColumnInfo(name = "ubicacion_latitud") val ubicacionLatitud: Double? = null,
    @ColumnInfo(name = "ubicacion_longitud") val ubicacionLongitud: Double? = null,
    @ColumnInfo(name = "sync_status") val syncStatus: String = SyncStatus.PENDING,
    val intentos: Int = 0,
    @ColumnInfo(name = "ultimo_error") val ultimoError: String? = null,
    @ColumnInfo(name = "actualizado_en") val actualizadoEn: Long
)

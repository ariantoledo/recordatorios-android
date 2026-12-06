package com.teclab.recordatorios.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Acceso a la tabla de recordatorios. Las consultas que usa la interfaz devuelven Flow, por lo
 * que cada cambio en la base se refleja automáticamente en las pantallas. Los registros marcados
 * PENDING_DELETE no aparecen nunca en las consultas de la interfaz.
 */
@Dao
interface RecordatorioDao {

    // ----- Consultas observables (interfaz) -----

    @Query(
        "SELECT * FROM recordatorios WHERE sync_status != 'PENDING_DELETE' " +
            "ORDER BY actualizado_en DESC, id DESC"
    )
    fun observarTodos(): Flow<List<RecordatorioEntity>>

    /**
     * Listado con filtros: ocultarCompletados = 1 excluye los completados y prioridad = 0 significa
     * "todas" (1 baja, 2 media, 3 alta).
     */
    @Query(
        "SELECT * FROM recordatorios WHERE sync_status != 'PENDING_DELETE' " +
            "AND (:ocultarCompletados = 0 OR estado != 'COMPLETADO') " +
            "AND (:prioridad = 0 OR prioridad = :prioridad) " +
            "ORDER BY actualizado_en DESC, id DESC"
    )
    fun observarFiltrado(ocultarCompletados: Int, prioridad: Int): Flow<List<RecordatorioEntity>>

    @Query("SELECT * FROM recordatorios WHERE categoria_id = :categoriaId AND sync_status != 'PENDING_DELETE' ORDER BY actualizado_en DESC")
    fun observarPorCategoria(categoriaId: String): Flow<List<RecordatorioEntity>>

    @Query("SELECT * FROM recordatorios WHERE id = :id AND sync_status != 'PENDING_DELETE'")
    fun observarPorId(id: Int): Flow<RecordatorioEntity?>

    @Query("SELECT COUNT(*) FROM recordatorios WHERE sync_status IN ('PENDING', 'PENDING_DELETE')")
    fun contarPendientes(): Flow<Int>

    @Query("SELECT COUNT(*) FROM recordatorios WHERE sync_status = 'ERROR'")
    fun contarConError(): Flow<Int>

    // ----- Consultas puntuales (sincronización) -----

    @Query("SELECT * FROM recordatorios WHERE id = :id")
    suspend fun obtenerPorId(id: Int): RecordatorioEntity?

    @Query("SELECT * FROM recordatorios WHERE client_id = :clientId")
    suspend fun obtenerPorClientId(clientId: String): RecordatorioEntity?

    @Query("SELECT * FROM recordatorios WHERE remote_id = :remoteId")
    suspend fun obtenerPorRemoteId(remoteId: Long): RecordatorioEntity?

    @Query("SELECT * FROM recordatorios WHERE sync_status IN ('PENDING', 'PENDING_DELETE') ORDER BY actualizado_en ASC, id ASC")
    suspend fun obtenerPendientes(): List<RecordatorioEntity>

    @Query("SELECT * FROM recordatorios WHERE sync_status = 'SYNCED' AND remote_id IS NOT NULL")
    suspend fun obtenerSincronizados(): List<RecordatorioEntity>

    // ----- Escritura -----

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertar(entidad: RecordatorioEntity): Long

    @Update
    suspend fun actualizar(entidad: RecordatorioEntity): Int

    @Query("DELETE FROM recordatorios WHERE id = :id")
    suspend fun eliminarPorId(id: Int): Int

    /** Baja lógica: el registro deja de verse y queda a la espera de confirmar la baja remota. */
    @Query(
        "UPDATE recordatorios SET sync_status = 'PENDING_DELETE', actualizado_en = :ahora, " +
            "intentos = 0, ultimo_error = NULL WHERE id = :id"
    )
    suspend fun marcarParaEliminar(id: Int, ahora: Long): Int

    @Query(
        "UPDATE recordatorios SET sync_status = 'PENDING_DELETE', actualizado_en = :ahora, " +
            "intentos = 0, ultimo_error = NULL WHERE sync_status != 'PENDING_DELETE'"
    )
    suspend fun marcarTodosParaEliminar(ahora: Long): Int

    /**
     * Confirma el envío. Solo pasa a SYNCED si el registro no cambió mientras se enviaba
     * (misma versión); si cambió, queda PENDING para enviarse otra vez. Una baja pendiente se conserva.
     */
    @Query(
        "UPDATE recordatorios SET remote_id = :remoteId, intentos = 0, ultimo_error = NULL, " +
            "sync_status = CASE " +
            "WHEN sync_status = 'PENDING_DELETE' THEN 'PENDING_DELETE' " +
            "WHEN actualizado_en = :version THEN 'SYNCED' " +
            "ELSE 'PENDING' END " +
            "WHERE id = :id"
    )
    suspend fun marcarSincronizado(id: Int, remoteId: Long, version: Long): Int

    /** Registra un intento fallido; con marcarError = 1 el registro pasa a ERROR. */
    @Query(
        "UPDATE recordatorios SET intentos = :intentos, ultimo_error = :error, " +
            "sync_status = CASE WHEN :marcarError = 1 THEN 'ERROR' ELSE sync_status END " +
            "WHERE id = :id AND actualizado_en = :version"
    )
    suspend fun registrarFallo(id: Int, intentos: Int, error: String, marcarError: Int, version: Long): Int

    /** Permite reintentar manualmente los registros que habían quedado en ERROR. */
    @Query("UPDATE recordatorios SET sync_status = 'PENDING', intentos = 0, ultimo_error = NULL WHERE sync_status = 'ERROR'")
    suspend fun reintentarConError(): Int
}

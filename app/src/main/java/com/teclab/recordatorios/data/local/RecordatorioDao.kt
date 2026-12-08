package com.teclab.recordatorios.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Acceso a la tabla de recordatorios. Todas las consultas reciben el uid de la cuenta activa y
 * solo devuelven registros de esa cuenta. Las que usa la interfaz devuelven Flow, por lo que cada
 * cambio en la base se refleja automáticamente en las pantallas. Los registros marcados
 * PENDING_DELETE no aparecen nunca en las consultas de la interfaz.
 */
@Dao
interface RecordatorioDao {

    // ----- Consultas observables (interfaz) -----

    @Query(
        "SELECT * FROM recordatorios WHERE owner_uid = :uid AND sync_status != 'PENDING_DELETE' " +
            "ORDER BY actualizado_en DESC, id DESC"
    )
    fun observarTodos(uid: String): Flow<List<RecordatorioEntity>>

    /**
     * Listado con filtros: ocultarCompletados = 1 excluye los completados y prioridad = 0 significa
     * "todas" (1 baja, 2 media, 3 alta).
     */
    @Query(
        "SELECT * FROM recordatorios WHERE owner_uid = :uid AND sync_status != 'PENDING_DELETE' " +
            "AND (:ocultarCompletados = 0 OR estado != 'COMPLETADO') " +
            "AND (:prioridad = 0 OR prioridad = :prioridad) " +
            "ORDER BY actualizado_en DESC, id DESC"
    )
    fun observarFiltrado(uid: String, ocultarCompletados: Int, prioridad: Int): Flow<List<RecordatorioEntity>>

    @Query(
        "SELECT * FROM recordatorios WHERE owner_uid = :uid AND categoria_id = :categoriaId " +
            "AND sync_status != 'PENDING_DELETE' ORDER BY actualizado_en DESC"
    )
    fun observarPorCategoria(uid: String, categoriaId: String): Flow<List<RecordatorioEntity>>

    @Query("SELECT * FROM recordatorios WHERE owner_uid = :uid AND id = :id AND sync_status != 'PENDING_DELETE'")
    fun observarPorId(uid: String, id: Int): Flow<RecordatorioEntity?>

    @Query("SELECT COUNT(*) FROM recordatorios WHERE owner_uid = :uid AND sync_status IN ('PENDING', 'PENDING_DELETE')")
    fun contarPendientes(uid: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM recordatorios WHERE owner_uid = :uid AND sync_status = 'ERROR'")
    fun contarConError(uid: String): Flow<Int>

    // ----- Consultas puntuales (sincronización) -----

    @Query("SELECT * FROM recordatorios WHERE owner_uid = :uid AND id = :id")
    suspend fun obtenerPorId(uid: String, id: Int): RecordatorioEntity?

    @Query("SELECT * FROM recordatorios WHERE owner_uid = :uid AND client_id = :clientId")
    suspend fun obtenerPorClientId(uid: String, clientId: String): RecordatorioEntity?

    @Query(
        "SELECT * FROM recordatorios WHERE owner_uid = :uid AND sync_status IN ('PENDING', 'PENDING_DELETE') " +
            "ORDER BY actualizado_en ASC, id ASC"
    )
    suspend fun obtenerPendientes(uid: String): List<RecordatorioEntity>

    @Query("SELECT * FROM recordatorios WHERE owner_uid = :uid AND sync_status = 'SYNCED'")
    suspend fun obtenerSincronizados(uid: String): List<RecordatorioEntity>

    // ----- Escritura -----

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertar(entidad: RecordatorioEntity): Long

    @Update
    suspend fun actualizar(entidad: RecordatorioEntity): Int

    @Query("DELETE FROM recordatorios WHERE owner_uid = :uid AND id = :id")
    suspend fun eliminarPorId(uid: String, id: Int): Int

    /** Baja lógica: el registro deja de verse y queda a la espera de confirmar la baja remota. */
    @Query(
        "UPDATE recordatorios SET sync_status = 'PENDING_DELETE', actualizado_en = :ahora, " +
            "intentos = 0, ultimo_error = NULL WHERE owner_uid = :uid AND id = :id"
    )
    suspend fun marcarParaEliminar(uid: String, id: Int, ahora: Long): Int

    @Query(
        "UPDATE recordatorios SET sync_status = 'PENDING_DELETE', actualizado_en = :ahora, " +
            "intentos = 0, ultimo_error = NULL WHERE owner_uid = :uid AND sync_status != 'PENDING_DELETE'"
    )
    suspend fun marcarTodosParaEliminar(uid: String, ahora: Long): Int

    /**
     * Confirma el envío. Solo pasa a SYNCED si el registro no cambió mientras se enviaba
     * (misma versión); si cambió, queda PENDING para enviarse otra vez. Una baja pendiente se conserva.
     */
    @Query(
        "UPDATE recordatorios SET intentos = 0, ultimo_error = NULL, " +
            "sync_status = CASE " +
            "WHEN sync_status = 'PENDING_DELETE' THEN 'PENDING_DELETE' " +
            "WHEN actualizado_en = :version THEN 'SYNCED' " +
            "ELSE 'PENDING' END " +
            "WHERE owner_uid = :uid AND id = :id"
    )
    suspend fun marcarSincronizado(uid: String, id: Int, version: Long): Int

    /** Registra un intento fallido; con marcarError = 1 el registro pasa a ERROR. */
    @Query(
        "UPDATE recordatorios SET intentos = :intentos, ultimo_error = :error, " +
            "sync_status = CASE WHEN :marcarError = 1 THEN 'ERROR' ELSE sync_status END " +
            "WHERE owner_uid = :uid AND id = :id AND actualizado_en = :version"
    )
    suspend fun registrarFallo(uid: String, id: Int, intentos: Int, error: String, marcarError: Int, version: Long): Int

    /** Permite reintentar manualmente los registros que habían quedado en ERROR. */
    @Query(
        "UPDATE recordatorios SET sync_status = 'PENDING', intentos = 0, ultimo_error = NULL " +
            "WHERE owner_uid = :uid AND sync_status = 'ERROR'"
    )
    suspend fun reintentarConError(uid: String): Int

    /**
     * Al cerrar sesión se borran las copias locales ya sincronizadas de esa cuenta (están en la
     * nube y se vuelven a bajar al iniciar sesión). Lo pendiente se conserva para no perder cambios.
     */
    @Query("DELETE FROM recordatorios WHERE owner_uid = :uid AND sync_status = 'SYNCED'")
    suspend fun eliminarSincronizados(uid: String): Int
}

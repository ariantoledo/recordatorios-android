package com.teclab.recordatorios.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase

/** Base de datos Room. Se obtiene siempre mediante obtener(): existe una única instancia. */
@Database(entities = [RecordatorioEntity::class], version = 2, exportSchema = true)
abstract class RecordatoriosDatabase : RoomDatabase() {

    abstract fun recordatorioDao(): RecordatorioDao

    companion object {
        @Volatile
        private var instancia: RecordatoriosDatabase? = null

        fun obtener(contexto: Context): RecordatoriosDatabase =
            instancia ?: synchronized(this) {
                instancia ?: Room.databaseBuilder(
                    contexto.applicationContext,
                    RecordatoriosDatabase::class.java,
                    "recordatorios.db"
                ).addMigrations(MIGRACION_1_2).build().also { instancia = it }
            }
    }
}

/**
 * Versión 1 -> 2: cada recordatorio pasa a pertenecer a una cuenta (owner_uid). Los registros que
 * ya existían quedan con owner_uid vacío: no corresponden a ninguna cuenta y no se muestran a nadie.
 * La migración conserva la tabla (no se usa una migración destructiva).
 */
val MIGRACION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE recordatorios ADD COLUMN owner_uid TEXT NOT NULL DEFAULT ''")
    }
}

/** Permite agrupar varias operaciones en una transacción sin que el repositorio conozca a Room. */
interface EjecutorTransacciones {
    suspend fun <T> enTransaccion(bloque: suspend () -> T): T
}

class EjecutorTransaccionesRoom(private val baseDeDatos: RecordatoriosDatabase) : EjecutorTransacciones {
    override suspend fun <T> enTransaccion(bloque: suspend () -> T): T =
        baseDeDatos.withTransaction { bloque() }
}

/** Implementación sin transacción real, para pruebas unitarias con un DAO en memoria. */
object SinTransaccion : EjecutorTransacciones {
    override suspend fun <T> enTransaccion(bloque: suspend () -> T): T = bloque()
}

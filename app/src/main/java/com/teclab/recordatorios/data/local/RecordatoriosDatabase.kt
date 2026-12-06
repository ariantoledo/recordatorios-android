package com.teclab.recordatorios.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction

/** Base de datos Room. Se obtiene siempre mediante obtener(): existe una única instancia. */
@Database(entities = [RecordatorioEntity::class], version = 1, exportSchema = true)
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
                ).build().also { instancia = it }
            }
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

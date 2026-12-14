package com.example.myapplication.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DatabaseProvider {

    @Volatile private var INSTANCE: AppDatabase? = null

    /** La cola offline suma el contador de intentos. */
    private val MIGRACION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE operaciones_pendientes " +
                    "ADD COLUMN intentos INTEGER NOT NULL DEFAULT 0"
            )
        }
    }

    fun getDatabase(context: Context): AppDatabase {
        return INSTANCE ?: synchronized(this) {
            val instance = Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "colegio_ev2_db"
            )
                .addMigrations(MIGRACION_7_8)
                // Solo para esquemas anteriores a v7 (instalaciones viejas).
                .fallbackToDestructiveMigration(dropAllTables = false)
                .build()
            INSTANCE = instance
            instance
        }
    }
}

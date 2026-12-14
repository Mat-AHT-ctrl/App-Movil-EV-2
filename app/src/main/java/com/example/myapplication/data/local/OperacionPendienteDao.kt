package com.example.myapplication.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.myapplication.model.OperacionPendiente

@Dao
interface OperacionPendienteDao {

    @Insert
    suspend fun insertar(operacion: OperacionPendiente): Long

    @Query("SELECT * FROM operaciones_pendientes ORDER BY id ASC")
    suspend fun todas(): List<OperacionPendiente>

    @Query("SELECT COUNT(*) FROM operaciones_pendientes")
    suspend fun contar(): Int

    @Query("UPDATE operaciones_pendientes SET intentos = intentos + 1 WHERE id = :id")
    suspend fun incrementarIntentos(id: Int)

    @Query("DELETE FROM operaciones_pendientes WHERE id = :id")
    suspend fun borrar(id: Int)

    @Query("DELETE FROM operaciones_pendientes")
    suspend fun borrarTodas()
}

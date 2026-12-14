package com.example.myapplication.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.myapplication.model.ArchivoItem
import kotlinx.coroutines.flow.Flow

@Dao
interface ArchivoDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(archivo: ArchivoItem): Long

    @Update
    suspend fun update(archivo: ArchivoItem): Int

    @Query("SELECT * FROM archivos WHERE remotoId = :remotoId LIMIT 1")
    suspend fun getByRemotoId(remotoId: String): ArchivoItem?

    @Query("SELECT * FROM archivos WHERE subido = 0")
    suspend fun getNoSubidos(): List<ArchivoItem>

    @Query("SELECT * FROM archivos ORDER BY fechaSubida DESC")
    suspend fun getAll(): List<ArchivoItem>

    @Query("SELECT * FROM archivos ORDER BY fechaSubida DESC")
    fun getAllFlow(): Flow<List<ArchivoItem>>

    @Query("SELECT * FROM archivos WHERE reservaId = :reservaId ORDER BY fechaSubida DESC")
    suspend fun getByReserva(reservaId: String): List<ArchivoItem>

    @Query("SELECT * FROM archivos WHERE reservaId = :reservaId ORDER BY fechaSubida DESC")
    fun getByReservaFlow(reservaId: String): Flow<List<ArchivoItem>>

    @Query("DELETE FROM archivos WHERE id = :id")
    suspend fun delete(id: String)
}

package com.example.myapplication.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.myapplication.model.NotificacionEntity

@Dao
interface NotificacionDao {

    @Query("SELECT * FROM notificaciones_local WHERE usuario_id = :usuarioId ORDER BY fecha_envio DESC")
    suspend fun getByUsuario(usuarioId: String): List<NotificacionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(notificaciones: List<NotificacionEntity>)

    @Query("DELETE FROM notificaciones_local WHERE usuario_id = :usuarioId")
    suspend fun deleteByUsuario(usuarioId: String)

    @Query("UPDATE notificaciones_local SET leida = 1 WHERE id = :id")
    suspend fun marcarLeida(id: String)

    @Query("UPDATE notificaciones_local SET leida = 1 WHERE usuario_id = :usuarioId")
    suspend fun marcarTodasComoLeidas(usuarioId: String)
}

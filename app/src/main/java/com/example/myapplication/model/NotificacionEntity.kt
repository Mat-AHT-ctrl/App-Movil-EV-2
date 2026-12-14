package com.example.myapplication.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notificaciones_local",
    indices = [Index(value = ["usuario_id"])]
)
data class NotificacionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "usuario_id") val usuarioId: String,
    val titulo: String,
    val mensaje: String,
    val tipo: String,
    @ColumnInfo(name = "fecha_envio") val fechaEnvio: String? = null,
    val leida: Boolean = false,
    @ColumnInfo(name = "reserva_id") val reservaId: String? = null
)

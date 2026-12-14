package com.example.myapplication.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "operaciones_pendientes")
data class OperacionPendiente(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val tipo: String,
    val payload: String,
    val entidadLocalId: Long? = null,
    val creadoEn: Long = System.currentTimeMillis(),
    val intentos: Int = 0
)

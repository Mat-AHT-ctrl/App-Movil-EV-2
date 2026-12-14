package com.example.myapplication.logic

object OfflineMensajes {


    fun esOffline(codigo: String): Boolean =
        codigo in setOf("SIN_CONEXION", "TIEMPO_AGOTADO")

    /** Traduce errores de red a un aviso amigable; el resto se muestra tal cual. */
    fun deError(codigo: String, mensajeBackend: String): String = when {
        esOffline(codigo) -> "Modo offline · mostrando datos guardados en el dispositivo"
        else -> mensajeBackend
    }
}

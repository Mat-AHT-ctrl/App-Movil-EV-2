package com.example.myapplication.data.remote

/**
 * Token de la sesión actual en memoria.
 * El interceptor de OkHttp lo lee en cada request; el ViewModel lo
 * carga desde SharedPreferences al restaurar la sesión.
 */
object SesionToken {
    @Volatile
    var token: String? = null
}

package com.example.myapplication.logic

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Hash de la contraseña que se guarda en Room para el login offline.
 * Nunca se guarda la contraseña en claro.
 */
object PasswordLocal {

    private const val PREFIJO = "pbkdf2"
    private const val SEPARADOR = ":"
    private const val ITERACIONES = 120_000
    private const val BITS = 256

    private val random = SecureRandom()

    fun esHash(valor: String?): Boolean =
        valor != null && valor.startsWith("$PREFIJO$SEPARADOR")

    fun hash(password: String): String {
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val derivado = derivar(password, salt, ITERACIONES)
        return listOf(
            PREFIJO,
            ITERACIONES.toString(),
            base64(salt),
            base64(derivado)
        ).joinToString(SEPARADOR)
    }

    /** Acepta hashes nuevos y, por compatibilidad, contraseñas antiguas en claro. */
    fun verificar(password: String, guardado: String?): Boolean {
        if (guardado == null) return false
        if (!esHash(guardado)) return guardado == password

        val partes = guardado.split(SEPARADOR)
        if (partes.size != 4) return false
        val iteraciones = partes[1].toIntOrNull() ?: return false
        val salt = desdeBase64(partes[2]) ?: return false
        val esperado = desdeBase64(partes[3]) ?: return false
        val calculado = derivar(password, salt, iteraciones)
        return calculado.contentEquals(esperado)
    }

    private fun derivar(password: String, salt: ByteArray, iteraciones: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iteraciones, BITS)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .encoded
    }

    private fun base64(bytes: ByteArray): String =
        Base64.getEncoder().encodeToString(bytes)

    private fun desdeBase64(texto: String): ByteArray? =
        try {
            Base64.getDecoder().decode(texto)
        } catch (_: Exception) {
            null
        }
}

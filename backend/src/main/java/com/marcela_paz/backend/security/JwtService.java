package com.marcela_paz.backend.security;

import com.marcela_paz.backend.model.Usuario;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Date;

/** Emite y valida los tokens de sesión de la API. */
@Service
public class JwtService {

    /** Solo para desarrollo local; en produccion se exige JWT_SECRET. */
    public static final String SECRETO_DESARROLLO = "dev-secret-cambiar-en-produccion-1234567890";

    private final SecretKey clave;
    private final long expiracionMs;

    public JwtService(
        @Value("${app.jwt.secret:}") String secret,
        @Value("${app.jwt.expiracion-minutos:720}") long minutos,
        Environment entorno
    ) {
        boolean produccion = Arrays.asList(entorno.getActiveProfiles()).contains("prod");
        String valor = secret == null ? "" : secret.trim();

        // Falla al arrancar en produccion si falta la clave o es la de desarrollo.
        if (produccion && (valor.length() < 32 || valor.equals(SECRETO_DESARROLLO))) {
            throw new IllegalStateException(
                "JWT_SECRET no configurado de forma segura: define una clave de al menos 32 caracteres en producción."
            );
        }
        if (valor.length() < 32) {
            valor = SECRETO_DESARROLLO;
        }

        this.clave = Keys.hmacShaKeyFor(valor.getBytes(StandardCharsets.UTF_8));
        this.expiracionMs = minutos * 60_000L;
    }

    public String generar(Usuario usuario) {
        Date ahora = new Date();
        return Jwts.builder()
            .subject(usuario.getId())
            .claim("email", usuario.getEmail())
            .claim("nombre", usuario.getNombre())
            .claim("rol", usuario.getRol().name())
            .claim("perfil", usuario.getPerfil().name())
            .issuedAt(ahora)
            .expiration(new Date(ahora.getTime() + expiracionMs))
            .signWith(clave)
            .compact();
    }

    public Claims validar(String token) {
        return Jwts.parser()
            .verifyWith(clave)
            .build()
            .parseSignedClaims(token)
            .getPayload();
    }
}

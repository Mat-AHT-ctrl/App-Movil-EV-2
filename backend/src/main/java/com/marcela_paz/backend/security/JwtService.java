package com.marcela_paz.backend.security;

import com.marcela_paz.backend.model.Usuario;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/** Emite y valida los tokens de sesión de la API. */
@Service
public class JwtService {

    private final SecretKey clave;
    private final long expiracionMs;

    public JwtService(
        @Value("${app.jwt.secret:dev-secret-cambiar-en-produccion-1234567890}") String secret,
        @Value("${app.jwt.expiracion-minutos:720}") long minutos
    ) {
        this.clave = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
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

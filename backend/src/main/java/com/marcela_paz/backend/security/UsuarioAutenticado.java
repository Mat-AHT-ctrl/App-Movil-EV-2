package com.marcela_paz.backend.security;

/** Datos del usuario que viajan en el token, disponibles en los controladores. */
public record UsuarioAutenticado(
    String id,
    String email,
    String nombre,
    String rol,
    String perfil
) {
    public boolean esAdmin() {
        return "ADMIN".equalsIgnoreCase(rol);
    }
}

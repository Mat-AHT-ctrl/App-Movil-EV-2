package com.marcela_paz.backend.security;

/**
 * Datos del usuario autenticado, calculados desde la BD en cada request.
 * admin = permiso efectivo de administración (superadmin o inspector autorizado).
 * superadmin = rol ADMIN original, con todos los poderes.
 */
public record UsuarioAutenticado(
    String id,
    String email,
    String nombre,
    String rol,
    String perfil,
    boolean admin,
    boolean superadmin
) {
    public boolean esAdmin() {
        return admin;
    }
}

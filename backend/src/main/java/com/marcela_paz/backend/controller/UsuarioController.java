package com.marcela_paz.backend.controller;

import com.marcela_paz.backend.dto.AutorizarAdminRequest;
import com.marcela_paz.backend.model.Usuario;
import com.marcela_paz.backend.repository.UsuarioRepository;
import com.marcela_paz.backend.security.UsuarioAutenticado;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Gestión de usuarios. Solo el superadmin (rol ADMIN) puede ver la lista
 * y autorizar/revocar poderes de administración a Inspectoría.
 */
@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    private static final ZoneId ZONA_COLEGIO = ZoneId.of("America/Santiago");

    @Autowired
    private UsuarioRepository usuarioRepository;

    @GetMapping
    @PreAuthorize("hasRole('SUPERADMIN')")
    public List<Map<String, Object>> listar() {
        return usuarioRepository.findAll().stream().map(this::datos).toList();
    }

    @PatchMapping("/{id}/autorizar-admin")
    @PreAuthorize("hasRole('SUPERADMIN')")
    public ResponseEntity<Map<String, Object>> autorizar(
        @PathVariable String id,
        @RequestBody AutorizarAdminRequest request,
        Authentication authentication
    ) {
        Usuario usuario = usuarioRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("USUARIO_NO_ENCONTRADO"));

        if (usuario.getRol() == Usuario.Rol.ADMIN) {
            throw new IllegalArgumentException("NO_SE_PUEDE_MODIFICAR_SUPERADMIN");
        }
        // Solo Inspectoría puede recibir poderes de administración.
        if (request.autorizado() && usuario.getPerfil() != Usuario.Perfil.INSPECTORIA) {
            throw new IllegalArgumentException("PERFIL_NO_AUTORIZABLE");
        }

        UsuarioAutenticado principal = (UsuarioAutenticado) authentication.getPrincipal();
        usuario.setAutorizadoAdmin(request.autorizado());
        usuario.setAutorizadoPor(request.autorizado() ? principal.id() : null);
        usuario.setFechaAutorizacion(request.autorizado() ? LocalDateTime.now(ZONA_COLEGIO) : null);
        usuarioRepository.save(usuario);

        return ResponseEntity.ok(datos(usuario));
    }

    private Map<String, Object> datos(Usuario usuario) {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("id", usuario.getId());
        resp.put("nombre", usuario.getNombre());
        resp.put("email", usuario.getEmail());
        resp.put("rol", usuario.getRol());
        resp.put("perfil", usuario.getPerfil());
        resp.put("autorizadoAdmin", Boolean.TRUE.equals(usuario.getAutorizadoAdmin()));
        resp.put("autorizadoPor", usuario.getAutorizadoPor());
        resp.put("fechaAutorizacion", usuario.getFechaAutorizacion());
        return resp;
    }
}

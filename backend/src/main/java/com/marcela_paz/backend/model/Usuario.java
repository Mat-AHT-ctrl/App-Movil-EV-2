package com.marcela_paz.backend.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "usuarios")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Usuario {

    @Id
    @Column(name = "id", length = 36)
    @Builder.Default
    private String id = UUID.randomUUID().toString();

    @Column(nullable = false)
    private String nombre;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String password;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private Rol rol;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private Perfil perfil;

    /** Inspectoría puede administrar solo si el superadmin lo autoriza. */
    @Column(name = "autorizado_admin", nullable = false)
    @Builder.Default
    private Boolean autorizadoAdmin = false;

    @Column(name = "autorizado_por")
    private String autorizadoPor;

    @Column(name = "fecha_autorizacion")
    private LocalDateTime fechaAutorizacion;

    public enum Rol {
        ADMIN, SOLICITANTE
    }

    public enum Perfil {
        INSPECTORIA, DOCENTE, UTP, DIRECCION, PIE
    }
}
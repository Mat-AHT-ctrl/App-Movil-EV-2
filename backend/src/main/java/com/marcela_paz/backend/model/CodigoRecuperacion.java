package com.marcela_paz.backend.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Código de recuperación de contraseña. Se guarda hasheado y con expiración,
 * así sobrevive a un reinicio del contenedor de Render.
 */
@Entity
@Table(name = "codigos_recuperacion",
    indexes = @Index(name = "idx_codigo_email", columnList = "email"))
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CodigoRecuperacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String email;

    @Column(name = "codigo_hash", nullable = false)
    private String codigoHash;

    @Column(nullable = false)
    private LocalDateTime expira;

    @Builder.Default
    private Boolean usado = false;
}

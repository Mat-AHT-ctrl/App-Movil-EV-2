package com.marcela_paz.backend.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Archivo o foto subida desde la app. Los bytes viven en la misma BD
 * (Render no tiene disco persistente entre despliegues).
 */
@Entity
@Table(name = "archivos_subidos",
    indexes = {
        @Index(name = "idx_archivo_usuario", columnList = "usuario_id"),
        @Index(name = "idx_archivo_reserva", columnList = "reserva_id")
    })
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ArchivoSubido {

    @Id
    @Column(name = "id", length = 36)
    @Builder.Default
    private String id = UUID.randomUUID().toString();

    @Column(name = "usuario_id", nullable = false)
    private String usuarioId;

    @Column(name = "usuario_nombre")
    private String usuarioNombre;

    @Column(name = "reserva_id", length = 36)
    private String reservaId;

    @Column(nullable = false)
    private String nombre;

    private String tipo;

    @Column(name = "mime_type")
    private String mimeType;

    private Long tamano;

    @Column(name = "fecha_subida")
    private LocalDateTime fechaSubida;


    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARBINARY)
    @Column(name = "contenido")
    private byte[] contenido;
}

package com.marcela_paz.backend.repository;

import com.marcela_paz.backend.model.ArchivoSubido;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ArchivoSubidoRepository extends JpaRepository<ArchivoSubido, String> {

    /** Metadatos de un archivo: nunca selecciona la columna "contenido". */
    interface ArchivoResumen {
        String getId();

        String getUsuarioId();

        String getUsuarioNombre();

        String getReservaId();

        String getNombre();

        String getTipo();

        String getMimeType();

        Long getTamano();

        LocalDateTime getFechaSubida();
    }

    /** Solo el dueño, para autorizar sin cargar los bytes. */
    interface ArchivoPropietario {
        String getUsuarioId();
    }

    <T> List<T> findAllByOrderByFechaSubidaDesc(Class<T> tipo);

    <T> List<T> findByUsuarioIdOrderByFechaSubidaDesc(String usuarioId, Class<T> tipo);

    <T> List<T> findByReservaIdOrderByFechaSubidaDesc(String reservaId, Class<T> tipo);

    @Query("select a.usuarioId as usuarioId from ArchivoSubido a where a.id = :id")
    Optional<ArchivoPropietario> findPropietarioById(@Param("id") String id);
}

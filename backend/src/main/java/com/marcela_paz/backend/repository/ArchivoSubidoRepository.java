package com.marcela_paz.backend.repository;

import com.marcela_paz.backend.model.ArchivoSubido;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ArchivoSubidoRepository extends JpaRepository<ArchivoSubido, String> {

    List<ArchivoSubido> findAllByOrderByFechaSubidaDesc();

    List<ArchivoSubido> findByUsuarioIdOrderByFechaSubidaDesc(String usuarioId);

    List<ArchivoSubido> findByReservaIdOrderByFechaSubidaDesc(String reservaId);
}

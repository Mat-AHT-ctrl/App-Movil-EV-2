package com.marcela_paz.backend.repository;

import com.marcela_paz.backend.model.CodigoRecuperacion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public interface CodigoRecuperacionRepository extends JpaRepository<CodigoRecuperacion, Long> {

    Optional<CodigoRecuperacion> findFirstByEmailAndUsadoFalseOrderByIdDesc(String email);

    @Transactional
    void deleteByEmail(String email);
}

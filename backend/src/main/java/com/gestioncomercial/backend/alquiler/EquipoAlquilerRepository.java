package com.gestioncomercial.backend.alquiler;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

interface EquipoAlquilerRepository extends JpaRepository<EquipoAlquiler, Long> {
    List<EquipoAlquiler> findAllByOrderByCodigoAsc();
    List<EquipoAlquiler> findByAptoTrueOrderByCodigoAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from EquipoAlquiler e where e.id = :id")
    Optional<EquipoAlquiler> bloquear(Long id);
}

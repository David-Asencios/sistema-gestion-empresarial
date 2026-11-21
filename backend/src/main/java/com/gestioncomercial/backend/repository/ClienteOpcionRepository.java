package com.gestioncomercial.backend.repository;

import com.gestioncomercial.backend.entity.ClienteOpcion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClienteOpcionRepository extends JpaRepository<ClienteOpcion, Long> {
    List<ClienteOpcion> findByClienteIdOrderByIdAsc(Long clienteId);
}

package com.gestioncomercial.backend.repository;

import com.gestioncomercial.backend.entity.Cliente;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface ClienteRepository extends JpaRepository<Cliente,Long> {

    boolean existsByRuc(String ruc);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cliente c where c.id = :id")
    Optional<Cliente> buscarParaEditar(@Param("id") Long id);

    @Query("""
            SELECT c FROM Cliente c
            WHERE (:activo IS NULL OR c.activo = :activo)
              AND (:patron IS NULL OR LOWER(c.razonSocial) LIKE :patron ESCAPE '!'
                   OR LOWER(c.nombreComercial) LIKE :patron ESCAPE '!'
                   OR LOWER(c.ruc) LIKE :patron ESCAPE '!'
                   OR LOWER(c.nombreContacto) LIKE :patron ESCAPE '!')
            """)
    Page<Cliente> buscar(@Param("patron") String patron, @Param("activo") Boolean activo, Pageable pagina);

}

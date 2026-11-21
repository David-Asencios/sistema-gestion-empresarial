package com.gestioncomercial.backend.repository;

import com.gestioncomercial.backend.entity.Producto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.Optional;

public interface ProductoRepository extends JpaRepository<Producto, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Producto c where c.id = :id")
    Optional<Producto> buscarParaActualizar(@Param("id") Long id);

    @Query("""
            SELECT c FROM Producto c
            WHERE (:patron IS NULL OR LOWER(c.nombre) LIKE :patron ESCAPE '!')
              AND (:activo IS NULL OR c.activo = :activo)
            """)
    Page<Producto> buscar(@Param("patron") String patron, @Param("activo") Boolean activo, Pageable pagina);
}

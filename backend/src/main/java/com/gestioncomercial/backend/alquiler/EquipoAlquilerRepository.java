package com.gestioncomercial.backend.alquiler;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

interface EquipoAlquilerRepository extends JpaRepository<EquipoAlquiler, Long> {
    List<EquipoAlquiler> findAllByOrderByCodigoAsc();
    @Query("""
            select e from EquipoAlquiler e
            where e.apto = true and not exists (
                select a.id from UnidadAlquiler a
                where a.equipo = e and a.estado in :estados
                and (:excepto is null or a.id <> :excepto)
                and a.entregaPrevista < :fin and a.devolucionPrevista > :inicio
            )
            order by e.codigo
            """)
    List<EquipoAlquiler> disponibles(List<UnidadAlquiler.Estado> estados,
                                    LocalDateTime inicio, LocalDateTime fin, Long excepto);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from EquipoAlquiler e where e.id = :id")
    Optional<EquipoAlquiler> bloquear(Long id);
}

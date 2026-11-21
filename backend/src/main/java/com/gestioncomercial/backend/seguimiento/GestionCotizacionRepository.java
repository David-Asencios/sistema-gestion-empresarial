package com.gestioncomercial.backend.seguimiento;

import com.gestioncomercial.backend.entity.EstadoCotizacion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

interface GestionCotizacionRepository extends JpaRepository<GestionCotizacion, Long> {
    Optional<GestionCotizacion> findFirstByCotizacionIdOrderByIdDesc(Long cotizacionId);
    List<GestionCotizacion> findByCotizacionIdOrderByIdDesc(Long cotizacionId);

    @Query("""
            select g from GestionCotizacion g
            join fetch g.cotizacion c join fetch c.cliente
            where c.estado = :estado and g.fecha is not null
            and g.id = (select max(h.id) from GestionCotizacion h where h.cotizacion = c)
            order by g.fecha, g.id
            """)
    List<GestionCotizacion> pendientes(EstadoCotizacion estado);
}

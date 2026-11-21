package com.gestioncomercial.backend.alquiler;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

interface UnidadAlquilerRepository extends JpaRepository<UnidadAlquiler, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from UnidadAlquiler a where a.id = :id")
    Optional<UnidadAlquiler> bloquear(Long id);

    @Query("""
            select a from UnidadAlquiler a join fetch a.equipo
            join fetch a.detalle d join fetch d.cotizacion c join fetch c.cliente
            where a.estado in :estados order by a.entregaPrevista, a.id
            """)
    List<UnidadAlquiler> agenda(List<UnidadAlquiler.Estado> estados);

    @Query(value = """
            select a from UnidadAlquiler a join fetch a.equipo
            join fetch a.detalle d join fetch d.cotizacion c join fetch c.cliente
            where (:cotizacionId is null or c.id = :cotizacionId) and (:estado is null or a.estado = :estado)
            """, countQuery = """
            select count(a) from UnidadAlquiler a
            where (:cotizacionId is null or a.detalle.cotizacion.id = :cotizacionId)
                and (:estado is null or a.estado = :estado)
            """)
    Page<UnidadAlquiler> listar(Long cotizacionId, UnidadAlquiler.Estado estado, Pageable pagina);

    @Query("""
            select count(a) from UnidadAlquiler a
            where a.equipo.id = :equipoId and a.estado in :estados
            and (:excepto is null or a.id <> :excepto)
            and a.entregaPrevista < :fin and a.devolucionPrevista > :inicio
            """)
    long cruces(Long equipoId, List<UnidadAlquiler.Estado> estados, LocalDateTime inicio, LocalDateTime fin, Long excepto);

    @Query("""
            select distinct a.equipo.id from UnidadAlquiler a
            where a.estado = :estado and a.equipo.id in :equipoIds
            """)
    List<Long> buscarEquiposPorEstado(UnidadAlquiler.Estado estado, Collection<Long> equipoIds);

    long countByDetalleIdAndEstadoNot(Long detalleId, UnidadAlquiler.Estado estado);
    interface Asignaciones {
        Long getDetalleId();
        long getCantidad();
    }

    @Query("""
            select a.detalle.id as detalleId, count(a) as cantidad
            from UnidadAlquiler a
            where a.detalle.cotizacion.id = :cotizacionId and a.estado <> :excluido
            group by a.detalle.id
            """)
    List<Asignaciones> contarAsignadasPorCotizacion(Long cotizacionId, UnidadAlquiler.Estado excluido);

    boolean existsByEquipoIdAndEstado(Long equipoId, UnidadAlquiler.Estado estado);
}

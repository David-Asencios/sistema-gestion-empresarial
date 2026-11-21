package com.gestioncomercial.backend.alquiler;

import com.gestioncomercial.backend.entity.DetalleCotizacion;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "unidades_alquiler", indexes = {
        @Index(name = "idx_alquiler_equipo_estado", columnList = "equipo_id,estado,entrega_prevista"),
        @Index(name = "idx_alquiler_detalle_estado", columnList = "detalle_id,estado")})
class UnidadAlquiler {
    enum Estado { PROGRAMADA, ENTREGADA, DEVUELTA, CANCELADA }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "equipo_id", nullable = false)
    EquipoAlquiler equipo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "detalle_id", nullable = false)
    DetalleCotizacion detalle;
    @Column(nullable = false, length = 200)
    String descripcion;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 12)
    Estado estado = Estado.PROGRAMADA;
    @Column(nullable = false, name = "entrega_prevista")
    LocalDateTime entregaPrevista;
    @Column(nullable = false)
    LocalDateTime devolucionPrevista;
    LocalDateTime entregaReal;
    LocalDateTime devolucionReal;
    @Column(length = 100)
    String recibidoPor;
    Boolean devueltoApto;
    @Column(length = 1000)
    String observacionDevolucion;

    protected UnidadAlquiler() {}

    UnidadAlquiler(EquipoAlquiler equipo, DetalleCotizacion detalle, LocalDateTime entrega, LocalDateTime devolucion) {
        this.equipo = equipo;
        this.detalle = detalle;
        this.descripcion = detalle.getDescripcion();
        this.entregaPrevista = entrega;
        this.devolucionPrevista = devolucion;
    }
}

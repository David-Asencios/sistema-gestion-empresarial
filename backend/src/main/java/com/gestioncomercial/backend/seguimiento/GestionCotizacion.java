package com.gestioncomercial.backend.seguimiento;

import com.gestioncomercial.backend.auth.EquipoComercial.Integrante;
import com.gestioncomercial.backend.entity.Cotizacion;
import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "gestiones_cotizacion", indexes = @Index(name = "idx_gestion_cotizacion_id",
        columnList = "cotizacion_id,id"))
class GestionCotizacion {
    enum Tipo { APERTURA, GESTION, CIERRE }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cotizacion_id", nullable = false)
    Cotizacion cotizacion;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 12)
    Tipo tipo;
    @Column(nullable = false)
    Instant momento;
    Long autorId;
    @Column(nullable = false, length = 100)
    String autor;
    @Column(length = 1000)
    String nota;
    LocalDate fecha;
    @Column(length = 250)
    String accion;
    Long responsableId;
    @Column(length = 100)
    String responsable;

    protected GestionCotizacion() {}

    GestionCotizacion(Cotizacion cotizacion, Tipo tipo, Integrante autor, String nota,
                      LocalDate fecha, String accion, Integrante responsable) {
        this.cotizacion = cotizacion;
        this.tipo = tipo;
        this.momento = Instant.now();
        this.autorId = autor == null ? null : autor.id();
        this.autor = autor == null ? "Sistema" : autor.nombre();
        this.nota = nota;
        this.fecha = fecha;
        this.accion = accion;
        this.responsableId = responsable == null ? null : responsable.id();
        this.responsable = responsable == null ? null : responsable.nombre();
    }
}

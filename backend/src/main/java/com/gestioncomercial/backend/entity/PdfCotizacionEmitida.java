package com.gestioncomercial.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "pdf_cotizaciones_emitidas")
public class PdfCotizacionEmitida {
    @Id
    private Long id;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cotizacion_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Cotizacion cotizacion;

    @Lob
    @Column(nullable = false, updatable = false, length = Integer.MAX_VALUE)
    private byte[] contenido;

    protected PdfCotizacionEmitida() {}

    public PdfCotizacionEmitida(Cotizacion cotizacion, byte[] contenido) {
        this.cotizacion = cotizacion;
        this.contenido = contenido;
    }

    public byte[] getContenido() {
        return contenido;
    }
}

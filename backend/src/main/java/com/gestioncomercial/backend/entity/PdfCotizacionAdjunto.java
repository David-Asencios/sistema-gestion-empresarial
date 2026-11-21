package com.gestioncomercial.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "pdf_cotizaciones_adjuntos")
public class PdfCotizacionAdjunto {
    @Id
    private Long id;
    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cotizacion_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Cotizacion cotizacion;
    @Lob
    @Column(nullable = false, columnDefinition = "LONGBLOB")
    private byte[] contenido;

    protected PdfCotizacionAdjunto() {}

    public PdfCotizacionAdjunto(Cotizacion cotizacion, byte[] contenido) {
        this.cotizacion = cotizacion;
        this.contenido = contenido.clone();
    }

    public byte[] getContenido() { return contenido.clone(); }
    public void setContenido(byte[] contenido) { this.contenido = contenido.clone(); }
}


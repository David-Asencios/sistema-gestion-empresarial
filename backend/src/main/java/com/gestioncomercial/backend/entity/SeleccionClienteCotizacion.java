package com.gestioncomercial.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public record SeleccionClienteCotizacion(
        @Column(name = "contacto_elegido_id") Long contactoId,
        @Column(name = "direccion_elegida_id") Long direccionId,
        @Column(name = "contacto_elegido_nombre", length = 100) String contacto,
        @Column(name = "contacto_elegido_telefono", length = 9) String telefono,
        @Column(name = "contacto_elegido_correo", length = 100) String correo,
        @Column(name = "direccion_elegida_texto", length = 250) String direccion) {
}

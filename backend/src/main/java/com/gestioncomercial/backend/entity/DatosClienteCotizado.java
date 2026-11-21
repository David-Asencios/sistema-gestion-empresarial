package com.gestioncomercial.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public record DatosClienteCotizado(
        @Column(name = "emitida_cliente_ruc", length = 11) String ruc,
        @Column(name = "emitida_cliente_razon_social", length = 100) String razonSocial,
        @Column(name = "emitida_cliente_contacto", length = 100) String nombreContacto,
        @Column(name = "emitida_cliente_telefono", length = 9) String telefono,
        @Column(name = "emitida_cliente_correo", length = 100) String correo,
        @Column(name = "emitida_cliente_direccion", length = 250) String direccion) {
    public static DatosClienteCotizado desde(Cliente cliente) {
        return new DatosClienteCotizado(cliente.getRuc(), cliente.getRazonSocial(), cliente.getNombreContacto(),
                cliente.getTelefono(), cliente.getCorreo(), cliente.getDireccion());
    }
}

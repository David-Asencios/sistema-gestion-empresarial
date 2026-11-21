package com.gestioncomercial.backend.dto;

import com.gestioncomercial.backend.entity.ClienteOpcion;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

public record ClienteOpcionesDTO(
        @NotNull @Size(max = 100) List<@NotNull @Valid Contacto> contactos,
        @NotNull @Size(max = 100) List<@NotNull @Valid Direccion> direcciones) {
    public record Contacto(@Positive Long id, @NotBlank @Size(max = 100) String nombre,
                           @Size(max = 9) String telefono, @Size(max = 9) String telefonoAlternativo,
                           @Email @Size(max = 100) String correo, boolean predeterminada) {
        public static Contacto desde(ClienteOpcion opcion) {
            return new Contacto(opcion.getId(), opcion.getNombre(), opcion.getTelefono(),
                    opcion.getTelefonoAlternativo(), opcion.getCorreo(), opcion.isPredeterminada());
        }
    }

    public record Direccion(@Positive Long id, @NotBlank @Size(max = 100) String nombre,
                            @NotBlank @Size(max = 250) String direccion, boolean predeterminada) {
        public static Direccion desde(ClienteOpcion opcion) {
            return new Direccion(opcion.getId(), opcion.getNombre(), opcion.getDireccion(), opcion.isPredeterminada());
        }
    }
}

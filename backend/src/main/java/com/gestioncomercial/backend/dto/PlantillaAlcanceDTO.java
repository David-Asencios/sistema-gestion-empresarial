package com.gestioncomercial.backend.dto;

import com.gestioncomercial.backend.entity.PlantillaAlcance;
import jakarta.validation.constraints.*;
import java.util.Set;

public final class PlantillaAlcanceDTO {
    private PlantillaAlcanceDTO() {}

    public record Solicitud(
            @NotBlank @Size(max = 150) String nombre,
            @NotBlank @Size(max = 60000) String texto,
            @NotNull Set<@NotNull @Positive Long> servicios,
            @NotNull Set<@NotNull @Positive Long> productos) {}

    public record Respuesta(Long id, String nombre, String texto, Set<Long> servicios, Set<Long> productos) {
        public static Respuesta desde(PlantillaAlcance plantilla) {
            return new Respuesta(plantilla.getId(), plantilla.getNombre(), plantilla.getTexto(),
                    Set.copyOf(plantilla.getServicios()), Set.copyOf(plantilla.getProductos()));
        }
    }
}

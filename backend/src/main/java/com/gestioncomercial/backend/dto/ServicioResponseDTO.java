package com.gestioncomercial.backend.dto;

import com.gestioncomercial.backend.entity.Servicio.Tipo;
import java.math.BigDecimal;

public record ServicioResponseDTO(
        Long id, String nombre, String descripcion, BigDecimal precioReferencial, Boolean activo, Tipo tipo) {
}

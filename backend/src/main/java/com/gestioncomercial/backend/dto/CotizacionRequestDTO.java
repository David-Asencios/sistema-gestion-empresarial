package com.gestioncomercial.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record CotizacionRequestDTO(
        @NotNull @Valid ReferenciaDTO cliente,
        LocalDate fechaEmision,
        @Positive Integer vigenciaDias,
        @Size(max = 150) String asunto,
        @Size(max = 60000) String alcanceServicio,
        @PositiveOrZero Long contactoId,
        @PositiveOrZero Long direccionId,
        @PositiveOrZero Long version) {
}

package com.gestioncomercial.backend.dto;

import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record ComentarioCotizacionRequestDTO(@Size(max = 4000) String comentarioInterno,
                                             @NotNull @PositiveOrZero Long version) {
}

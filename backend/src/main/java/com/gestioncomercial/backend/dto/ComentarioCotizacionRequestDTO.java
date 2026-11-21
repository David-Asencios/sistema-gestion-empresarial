package com.gestioncomercial.backend.dto;

import jakarta.validation.constraints.Size;

public record ComentarioCotizacionRequestDTO(@Size(max = 4000) String comentarioInterno) {
}

package com.gestioncomercial.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record CotizacionAdjuntaRequestDTO(
        @NotNull @Valid CotizacionRequestDTO cotizacion,
        boolean pdfAdjunto,
        @Size(max = 100) String referenciaPdf,
        @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal subtotal,
        @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal igv,
        @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal total) {}


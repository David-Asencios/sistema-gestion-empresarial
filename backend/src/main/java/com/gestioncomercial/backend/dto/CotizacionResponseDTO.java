package com.gestioncomercial.backend.dto;

import com.gestioncomercial.backend.entity.EstadoCotizacion;
import java.math.BigDecimal;
import java.time.LocalDate;

public record CotizacionResponseDTO(
        Long id, String codigo, LocalDate fechaEmision, LocalDate fechaVencimiento,
        Integer vigenciaDias, String asunto, String alcanceServicio, String comentarioInterno, EstadoCotizacion estado,
        BigDecimal subtotal, BigDecimal igv, BigDecimal total,
        ClienteResponseDTO cliente, boolean emisionArchivada, Long contactoId, Long direccionId,
        boolean pdfAdjunto, String referenciaPdf, String nombrePdf, Long version) {
}

package com.gestioncomercial.backend.controller;

import com.gestioncomercial.backend.entity.Cotizacion;
import com.gestioncomercial.backend.dto.ComentarioCotizacionRequestDTO;
import com.gestioncomercial.backend.dto.CotizacionMapper;
import com.gestioncomercial.backend.dto.CotizacionRequestDTO;
import com.gestioncomercial.backend.dto.CotizacionResponseDTO;
import com.gestioncomercial.backend.dto.PaginaResponseDTO;
import com.gestioncomercial.backend.entity.EstadoCotizacion;
import com.gestioncomercial.backend.service.CotizacionPdfService;
import com.gestioncomercial.backend.service.CotizacionService;
import jakarta.validation.Valid;
import com.gestioncomercial.backend.dto.CotizacionAdjuntaRequestDTO;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.format.annotation.DateTimeFormat;

import java.util.List;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/cotizaciones")
public class CotizacionController {

    private final CotizacionService cotizacionService;
    private final CotizacionPdfService cotizacionPdfService;

    public CotizacionController(CotizacionService cotizacionService, CotizacionPdfService cotizacionPdfService) {

        this.cotizacionService = cotizacionService;
        this.cotizacionPdfService = cotizacionPdfService;
    }

    @PostMapping(value = "/pdf-adjunto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CotizacionResponseDTO> crearAdjunta(
            @Valid @RequestPart("datos") CotizacionAdjuntaRequestDTO datos,
            @RequestPart(value = "archivo", required = false) MultipartFile archivo) {
        return ResponseEntity.status(HttpStatus.CREATED).body(CotizacionMapper.toResponse(
                cotizacionService.guardarAdjunta(null, datos, archivo)));
    }

    @PutMapping(value = "/{id}/pdf-adjunto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CotizacionResponseDTO actualizarAdjunta(@PathVariable Long id,
            @Valid @RequestPart("datos") CotizacionAdjuntaRequestDTO datos,
            @RequestPart(value = "archivo", required = false) MultipartFile archivo) {
        return CotizacionMapper.toResponse(cotizacionService.guardarAdjunta(id, datos, archivo));
    }

    @GetMapping
    public ResponseEntity<List<CotizacionResponseDTO>> listarCotizaciones() {

        List<Cotizacion> cotizaciones = cotizacionService.listarCotizaciones();

        return ResponseEntity.ok(cotizaciones.stream().map(CotizacionMapper::toResponse).toList());
    }

    @GetMapping("/buscar")
    public ResponseEntity<PaginaResponseDTO<CotizacionResponseDTO>> buscarCotizaciones(
            @RequestParam(required = false) String codigo,
            @RequestParam(required = false) Long clienteId,
            @RequestParam(required = false) String cliente,
            @RequestParam(required = false) EstadoCotizacion estado,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaDesde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaHasta,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int tamano,
            @RequestParam(defaultValue = "id") String orden,
            @RequestParam(defaultValue = "asc") String direccion) {
        var resultado = cotizacionService.buscarCotizaciones(codigo, clienteId, cliente,
                estado, fechaDesde, fechaHasta, pagina, tamano, orden, direccion)
                .map(CotizacionMapper::toResponse);
        return ResponseEntity.ok(PaginaResponseDTO.desde(resultado));
    }

    @GetMapping("/codigo/{codigo}")
    public ResponseEntity<CotizacionResponseDTO> buscarPorCodigo(@PathVariable String codigo) {

        return ResponseEntity.ok(CotizacionMapper.toResponse(cotizacionService.buscarPorCodigo(codigo)));

    }

    @GetMapping("/{id}")
    public ResponseEntity<CotizacionResponseDTO> buscarCotizacionPorId( @PathVariable Long id) {

        Cotizacion cotizacion = cotizacionService.buscarCotizacionPorId(id);

        return ResponseEntity.ok(CotizacionMapper.toResponse(cotizacion));
    }

    @PostMapping
    public ResponseEntity<CotizacionResponseDTO> guardarCotizacion( @Valid @RequestBody CotizacionRequestDTO cotizacion) {

        Cotizacion cotizacionGuardada = cotizacionService.guardarCotizacion(CotizacionMapper.toEntity(cotizacion));

        return ResponseEntity.status(HttpStatus.CREATED).body(CotizacionMapper.toResponse(cotizacionGuardada));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CotizacionResponseDTO> actualizarCotizacion(
            @PathVariable Long id, @Valid @RequestBody CotizacionRequestDTO cotizacion) {

        Cotizacion cotizacionActualizada = cotizacionService.actualizarCotizacion(id,CotizacionMapper.toEntity(cotizacion));

        return ResponseEntity.ok(CotizacionMapper.toResponse(cotizacionActualizada));
    }

    @PatchMapping("/{id}/estado")
    public ResponseEntity<CotizacionResponseDTO> actualizarEstadoCotizacion(
            @PathVariable Long id,
            @RequestBody EstadoCotizacion nuevoEstado) {

        Cotizacion cotizacionActualizada =
                cotizacionService.actualizarEstadoCotizacion(id, nuevoEstado);

        return ResponseEntity.ok(CotizacionMapper.toResponse(cotizacionActualizada));
    }

    @PatchMapping("/{id}/comentario-interno")
    public ResponseEntity<CotizacionResponseDTO> actualizarComentarioInterno(
            @PathVariable Long id, @Valid @RequestBody ComentarioCotizacionRequestDTO comentario) {
        return ResponseEntity.ok(CotizacionMapper.toResponse(
                cotizacionService.actualizarComentarioInterno(id, comentario.comentarioInterno(), comentario.version())));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminarCotizacion( @PathVariable Long id) {

        cotizacionService.eliminarCotizacion(id);

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{codigo}/pdf")
    public ResponseEntity<byte[]> descargarPdf(@PathVariable String codigo,
                                                @RequestParam(defaultValue = "false") boolean vistaPrevia) {

        byte[] pdf = cotizacionPdfService.generarPdf(codigo);

        HttpHeaders headers = new HttpHeaders();

        headers.setContentType(MediaType.APPLICATION_PDF);

        var disposicion = vistaPrevia ? ContentDisposition.inline() : ContentDisposition.attachment();
        headers.setContentDisposition(disposicion.filename(codigo + ".pdf").build());

        headers.setContentLength(pdf.length);

        return new ResponseEntity<>(
                pdf,
                headers,
                HttpStatus.OK
        );
    }

}

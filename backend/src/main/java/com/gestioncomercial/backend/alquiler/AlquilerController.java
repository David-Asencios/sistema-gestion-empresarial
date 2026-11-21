package com.gestioncomercial.backend.alquiler;

import com.gestioncomercial.backend.dto.PaginaResponseDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/alquileres")
class AlquilerController {
    private final AlquilerService alquileres;

    AlquilerController(AlquilerService alquileres) {
        this.alquileres = alquileres;
    }

    @GetMapping("/equipos")
    List<AlquilerService.Equipo> equipos() { return alquileres.equipos(); }

    @PostMapping("/equipos")
    AlquilerService.Equipo crearEquipo(@Valid @RequestBody FichaEquipo ficha) {
        return alquileres.guardarEquipo(null, ficha);
    }

    @PutMapping("/equipos/{id}")
    AlquilerService.Equipo editarEquipo(@PathVariable Long id, @Valid @RequestBody FichaEquipo ficha) {
        return alquileres.guardarEquipo(id, ficha);
    }

    @GetMapping
    PaginaResponseDTO<AlquilerService.Alquiler> listar(@RequestParam(required = false) Long cotizacionId,
            @RequestParam(required = false) UnidadAlquiler.Estado estado, @RequestParam(defaultValue = "0") int pagina) {
        return alquileres.listar(cotizacionId, estado, pagina);
    }

    @GetMapping("/cotizacion/{id}")
    List<AlquilerService.Item> items(@PathVariable Long id) { return alquileres.items(id); }

    @GetMapping("/disponibles")
    List<AlquilerService.Equipo> disponibles(@RequestParam Long detalleId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime entregaPrevista,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime devolucionPrevista,
            @RequestParam(required = false) Long excepto) {
        return alquileres.disponibles(detalleId, entregaPrevista, devolucionPrevista, excepto);
    }

    @PostMapping
    List<AlquilerService.Alquiler> programar(@Valid @RequestBody Programacion datos) {
        return alquileres.programar(datos);
    }

    @PutMapping("/{id}/programacion")
    AlquilerService.Alquiler reprogramar(@PathVariable Long id, @Valid @RequestBody Reprogramacion datos) {
        return alquileres.reprogramar(id, datos);
    }

    @PostMapping("/{id}/entrega")
    AlquilerService.Alquiler entregar(@PathVariable Long id, @Valid @RequestBody Entrega datos) {
        return alquileres.entregar(id, datos.recibidoPor());
    }

    @PostMapping("/{id}/devolucion")
    AlquilerService.Alquiler devolver(@PathVariable Long id, @Valid @RequestBody Devolucion datos) {
        return alquileres.devolver(id, datos);
    }

    @PostMapping("/{id}/cancelacion")
    AlquilerService.Alquiler cancelar(@PathVariable Long id) { return alquileres.cancelar(id); }

    record FichaEquipo(@NotBlank @Size(max = 30) String codigo, @Size(max = 60) String serie,
                       @NotBlank @Size(max = 100) String nombre, LocalDate calibracionHasta,
                       @NotNull Boolean apto, @Size(max = 1000) String motivoBloqueo) {}
    record Programacion(@NotNull @Positive Long detalleId, @NotEmpty @Size(max = 100) List<@NotNull @Positive Long> equipos,
                        @NotNull LocalDateTime entregaPrevista, @NotNull LocalDateTime devolucionPrevista) {}
    record Reprogramacion(@NotNull @Positive Long equipoId,
                          @NotNull LocalDateTime entregaPrevista, @NotNull LocalDateTime devolucionPrevista) {}
    record Entrega(@NotBlank @Size(max = 100) String recibidoPor) {}
    record Devolucion(@NotNull Boolean apto, @Size(max = 1000) String observacion) {}
}

package com.gestioncomercial.backend.seguimiento;

import com.gestioncomercial.backend.auth.EquipoComercial;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/cotizaciones")
class SeguimientoController {
    private final SeguimientoService seguimiento;
    private final EquipoComercial equipo;

    SeguimientoController(SeguimientoService seguimiento, EquipoComercial equipo) {
        this.seguimiento = seguimiento;
        this.equipo = equipo;
    }

    @GetMapping("/seguimiento")
    SeguimientoService.Bandeja bandeja() {
        return seguimiento.bandeja();
    }

    @GetMapping("/seguimiento/responsables")
    List<EquipoComercial.Integrante> responsables() {
        return equipo.disponibles();
    }

    @GetMapping("/{id}/seguimiento")
    List<SeguimientoService.Evento> historial(@PathVariable Long id) {
        return seguimiento.historial(id);
    }

    @PostMapping("/{id}/seguimiento")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void registrar(@PathVariable Long id, @Valid @RequestBody Registro datos) {
        seguimiento.registrar(id, datos.ultimoId(), datos.fecha(), datos.accion(), datos.responsableId(), datos.nota());
    }

    @PostMapping("/{id}/seguimiento/cerrar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cerrar(@PathVariable Long id, @Valid @RequestBody Cierre datos) {
        seguimiento.cerrar(id, datos.ultimoId(), datos.nota().strip());
    }

    record Registro(@Positive Long ultimoId, @NotNull LocalDate fecha,
                    @NotBlank @Size(max = 250) String accion, @Positive Long responsableId,
                    @Size(max = 1000) String nota) {}
    record Cierre(@NotNull @Positive Long ultimoId, @NotBlank @Size(max = 1000) String nota) {}
}

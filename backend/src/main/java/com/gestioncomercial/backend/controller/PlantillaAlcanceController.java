package com.gestioncomercial.backend.controller;

import com.gestioncomercial.backend.entity.PlantillaAlcance;
import com.gestioncomercial.backend.exception.RecursoNoEncontradoException;
import com.gestioncomercial.backend.repository.PlantillaAlcanceRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/plantillas-alcance")
public class PlantillaAlcanceController {

    private final PlantillaAlcanceRepository plantillas;

    public PlantillaAlcanceController(PlantillaAlcanceRepository plantillas) {
        this.plantillas = plantillas;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<Respuesta> listar() {
        return plantillas.findAllByOrderByNombreAscIdAsc().stream().map(Respuesta::desde).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Respuesta crear(@Valid @RequestBody Solicitud datos) {
        return Respuesta.desde(plantillas.save(new PlantillaAlcance(
                datos.nombre(), datos.texto(), datos.servicios(), datos.productos())));
    }

    @PutMapping("/{id}")
    @Transactional
    public Respuesta actualizar(@PathVariable Long id, @Valid @RequestBody Solicitud datos) {
        PlantillaAlcance plantilla = buscar(id);
        plantilla.actualizar(datos.nombre(), datos.texto(), datos.servicios(), datos.productos());
        return Respuesta.desde(plantilla);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void eliminar(@PathVariable Long id) {
        plantillas.delete(buscar(id));
    }

    private PlantillaAlcance buscar(Long id) {
        return plantillas.findById(id).orElseThrow(
                () -> new RecursoNoEncontradoException("No se encontró la plantilla de alcances."));
    }

    public record Solicitud(
            @NotBlank @Size(max = 150) String nombre,
            @NotBlank @Size(max = 60000) String texto,
            @NotNull Set<@NotNull @Positive Long> servicios,
            @NotNull Set<@NotNull @Positive Long> productos) {
    }

    public record Respuesta(Long id, String nombre, String texto, Set<Long> servicios, Set<Long> productos) {
        static Respuesta desde(PlantillaAlcance plantilla) {
            return new Respuesta(plantilla.getId(), plantilla.getNombre(), plantilla.getTexto(),
                    Set.copyOf(plantilla.getServicios()), Set.copyOf(plantilla.getProductos()));
        }
    }
}

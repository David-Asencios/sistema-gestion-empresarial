package com.gestioncomercial.backend.controller;

import com.gestioncomercial.backend.dto.PlantillaAlcanceDTO.Solicitud;
import com.gestioncomercial.backend.dto.PlantillaAlcanceDTO.Respuesta;
import com.gestioncomercial.backend.service.PlantillaAlcanceService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/plantillas-alcance")
public class PlantillaAlcanceController {

    private final PlantillaAlcanceService plantillas;

    public PlantillaAlcanceController(PlantillaAlcanceService plantillas) {
        this.plantillas = plantillas;
    }

    @GetMapping
    public List<Respuesta> listar() {
        return plantillas.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Respuesta crear(@Valid @RequestBody Solicitud datos) {
        return plantillas.guardar(null, datos);
    }

    @PutMapping("/{id}")
    public Respuesta actualizar(@PathVariable Long id, @Valid @RequestBody Solicitud datos) {
        return plantillas.guardar(id, datos);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable Long id) {
        plantillas.eliminar(id);
    }
}

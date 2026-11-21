package com.gestioncomercial.backend.service;

import com.gestioncomercial.backend.dto.PlantillaAlcanceDTO.*;
import com.gestioncomercial.backend.entity.PlantillaAlcance;
import com.gestioncomercial.backend.exception.RecursoNoEncontradoException;
import com.gestioncomercial.backend.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class PlantillaAlcanceService {
    private final PlantillaAlcanceRepository plantillas;
    private final ServicioRepository servicios;
    private final ProductoRepository productos;

    public PlantillaAlcanceService(PlantillaAlcanceRepository plantillas,
                                   ServicioRepository servicios, ProductoRepository productos) {
        this.plantillas = plantillas;
        this.servicios = servicios;
        this.productos = productos;
    }

    @Transactional(readOnly = true)
    public List<Respuesta> listar() {
        var listado = plantillas.findAllByOrderByNombreAscIdAsc();
        if (listado.isEmpty()) return List.of();
        // Misma transacción/contexto: completa los productos de esas entidades.
        plantillas.cargarProductosDelListado();
        return listado.stream().map(Respuesta::desde).toList();
    }

    @Transactional
    public Respuesta guardar(Long id, Solicitud datos) {
        // Mismo orden en todas las operaciones: un borrado del catálogo no puede
        // intercalarse entre comprobar la existencia y guardar las asociaciones.
        datos.servicios().stream().sorted().forEach(servicioId ->
                servicios.buscarParaActualizar(servicioId).orElseThrow(() ->
                        new IllegalArgumentException("Uno de los servicios seleccionados no existe.")));
        datos.productos().stream().sorted().forEach(productoId ->
                productos.buscarParaActualizar(productoId).orElseThrow(() ->
                        new IllegalArgumentException("Uno de los productos seleccionados no existe.")));
        if (id == null) {
            return Respuesta.desde(plantillas.save(new PlantillaAlcance(
                    datos.nombre(), datos.texto(), datos.servicios(), datos.productos())));
        }
        var plantilla = buscar(id);
        plantilla.actualizar(datos.nombre(), datos.texto(), datos.servicios(), datos.productos());
        return Respuesta.desde(plantilla);
    }

    @Transactional
    public void eliminar(Long id) {
        plantillas.delete(buscar(id));
    }

    private PlantillaAlcance buscar(Long id) {
        return plantillas.findById(id).orElseThrow(() ->
                new RecursoNoEncontradoException("No se encontró la plantilla de alcances."));
    }
}

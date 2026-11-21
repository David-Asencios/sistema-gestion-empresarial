package com.gestioncomercial.backend.service;

import com.gestioncomercial.backend.entity.Servicio;
import com.gestioncomercial.backend.exception.RecursoNoEncontradoException;
import com.gestioncomercial.backend.repository.ServicioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.gestioncomercial.backend.repository.PlantillaAlcanceRepository;
import com.gestioncomercial.backend.exception.RecursoEnUsoException;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.Set;

@Service
public class ServicioService {

    private final ServicioRepository servicioRepository;
    private final PlantillaAlcanceRepository plantillas;

    public ServicioService(ServicioRepository servicioRepository, PlantillaAlcanceRepository plantillas) {
        this.servicioRepository = servicioRepository;
        this.plantillas = plantillas;
    }

    public List<Servicio> listarServicios() {
        return servicioRepository.findAll();
    }

    public Page<Servicio> buscarServicios(String texto, Boolean activo, int pagina, int tamano,
                                         String orden, String direccion) {
        var solicitud = ConsultaPaginada.pagina(pagina, tamano, orden, direccion,
                Set.of("id", "nombre", "precioReferencial"));
        return servicioRepository.buscar(ConsultaPaginada.patron(texto), activo, solicitud);
    }

    public Servicio buscarServicioPorId(Long id) {
        return servicioRepository.findById(id)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                "Servicio no encontrado con ID: " + id
                        )
                );
    }

    @Transactional
    public Servicio guardarServicio(Servicio servicio) {
        TextoEnriquecido.validarTamano(servicio.getDescripcion());
        if (servicio.getTipo() == null) servicio.setTipo(Servicio.Tipo.SERVICIO);
        return servicioRepository.save(servicio);
    }

    @Transactional
    public void eliminarServicio(Long id) {
        Servicio servicio = servicioRepository.buscarParaActualizar(id).orElseThrow(() ->
                new RecursoNoEncontradoException("Servicio no encontrado con ID: " + id));
        if (plantillas.contarPorServicio(id) > 0) {
            throw new RecursoEnUsoException("El servicio está asociado a una plantilla. Puedes desactivarlo o quitar la asociación antes de eliminarlo.");
        }
        servicioRepository.delete(servicio);
    }

    @Transactional
    public Servicio actualizarServicio(Long id, Servicio servicio){

        TextoEnriquecido.validarTamano(servicio.getDescripcion());

        Servicio servicioExistente = buscarServicioPorId(id);

        servicioExistente.setNombre(servicio.getNombre());
        servicioExistente.setDescripcion(servicio.getDescripcion());
        servicioExistente.setPrecioReferencial( servicio.getPrecioReferencial());
        servicioExistente.setActivo(servicio.getActivo());
        if (servicio.getTipo() != null) servicioExistente.setTipo(servicio.getTipo());

        return servicioRepository.save(servicioExistente);
    }


}


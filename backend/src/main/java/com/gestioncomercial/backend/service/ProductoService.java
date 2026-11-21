package com.gestioncomercial.backend.service;

import com.gestioncomercial.backend.entity.Producto;
import com.gestioncomercial.backend.exception.RecursoNoEncontradoException;
import com.gestioncomercial.backend.repository.ProductoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.gestioncomercial.backend.repository.PlantillaAlcanceRepository;
import com.gestioncomercial.backend.exception.RecursoEnUsoException;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.Set;

@Service
public class ProductoService {

    private final ProductoRepository productoRepository;
    private final PlantillaAlcanceRepository plantillas;

    public ProductoService(ProductoRepository productoRepository, PlantillaAlcanceRepository plantillas) {
        this.productoRepository = productoRepository;
        this.plantillas = plantillas;
    }

    public List<Producto> listarProductos() {
        return productoRepository.findAll();
    }

    public Page<Producto> buscarProductos(String texto, Boolean activo, int pagina, int tamano,
                                         String orden, String direccion) {
        var solicitud = ConsultaPaginada.pagina(pagina, tamano, orden, direccion,
                Set.of("id", "nombre", "precioReferencial"));
        return productoRepository.buscar(ConsultaPaginada.patron(texto), activo, solicitud);
    }

    public Producto buscarProductoPorId(Long id) {
        return productoRepository.findById(id)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                "Producto no encontrado con ID: " + id
                        )
                );
    }

    @Transactional
    public Producto guardarProducto(Producto producto) {
        TextoEnriquecido.validarTamano(producto.getDescripcion());
        return productoRepository.save(producto);
    }

    @Transactional
    public Producto actualizarProducto(Long id, Producto producto){

        TextoEnriquecido.validarTamano(producto.getDescripcion());

        Producto productoExistente = buscarProductoPorId(id);

        productoExistente.setNombre(producto.getNombre());
        productoExistente.setDescripcion(producto.getDescripcion());
        productoExistente.setPrecioReferencial(producto.getPrecioReferencial());
        productoExistente.setActivo(producto.getActivo());

        return productoRepository.save(productoExistente);

    }

    @Transactional
    public void eliminarProducto(Long id) {
        Producto producto = productoRepository.buscarParaActualizar(id).orElseThrow(() ->
                new RecursoNoEncontradoException("Producto no encontrado con ID: " + id));
        if (plantillas.contarPorProducto(id) > 0) {
            throw new RecursoEnUsoException("El producto está asociado a una plantilla. Puedes desactivarlo o quitar la asociación antes de eliminarlo.");
        }
        productoRepository.delete(producto);
    }
}

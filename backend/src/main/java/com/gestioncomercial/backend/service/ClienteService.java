package com.gestioncomercial.backend.service;

import com.gestioncomercial.backend.dto.ClienteOpcionesDTO;
import com.gestioncomercial.backend.entity.Cliente;
import com.gestioncomercial.backend.entity.ClienteOpcion;
import com.gestioncomercial.backend.entity.ClienteOpcion.Tipo;
import com.gestioncomercial.backend.exception.RecursoDuplicadoException;
import com.gestioncomercial.backend.exception.RecursoNoEncontradoException;
import com.gestioncomercial.backend.repository.ClienteRepository;
import com.gestioncomercial.backend.repository.ClienteOpcionRepository;
import com.gestioncomercial.backend.repository.CotizacionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class ClienteService {

    private final ClienteRepository clienteRepository;
    private final ClienteOpcionRepository opcionesRepository;

    private final CotizacionRepository cotizacionRepository;

    public ClienteService(ClienteRepository clienteRepository, CotizacionRepository cotizacionRepository,
                          ClienteOpcionRepository opcionesRepository) {
        this.cotizacionRepository = cotizacionRepository;
        this.clienteRepository = clienteRepository;
        this.opcionesRepository = opcionesRepository;
    }


    @Transactional
    public Cliente guardarCliente(Cliente cliente, ClienteOpcionesDTO opciones) {
        cliente.setVersion(null);

        cliente.setRuc(normalizarRuc(cliente.getRuc()));
        if (cliente.getRuc() != null && clienteRepository.existsByRuc(cliente.getRuc())) {
            throw new RecursoDuplicadoException(
                    "Ya existe un cliente registrado con el RUC: "
                            + cliente.getRuc()
            );
        }

        Cliente guardado = clienteRepository.save(cliente);
        if (opciones != null) guardarOpciones(guardado, opciones);
        return guardado;
    }


    public List<Cliente> listarClientes(){
        return clienteRepository.findAll();
    }

    public Page<Cliente> buscarClientes(String texto, Boolean activo, int pagina, int tamano,
                                       String orden, String direccion) {
        var solicitud = ConsultaPaginada.pagina(pagina, tamano, orden, direccion,
                Set.of("id", "razonSocial", "ruc", "nombreContacto", "activo"));
        return clienteRepository.buscar(ConsultaPaginada.patron(texto), activo, solicitud);
    }

    public Cliente buscarClientePorId(Long id){
        return clienteRepository.findById(id).orElseThrow(()
                -> new RecursoNoEncontradoException("Cliente no encontrado con ID: " + id));
    }

    @Transactional
    public void eliminarCliente(Long id){

        Cliente cliente = buscarClientePorId(id);

        if (cotizacionRepository.existsByClienteId(id)) {
            throw new IllegalArgumentException("El cliente tiene cotizaciones. Puedes desactivarlo para conservar su historial.");
        }
        clienteRepository.delete(cliente);

    }


    @Transactional
    public Cliente actualizarCliente(Long id, Cliente cliente, ClienteOpcionesDTO opciones) {

        Cliente actual = clienteRepository.buscarParaEditar(id).orElseThrow(() ->
                new RecursoNoEncontradoException("Cliente no encontrado con ID: " + id));
        VersionEdicion.comprobar(cliente.getVersion(), actual.getVersion());

        cliente.setRuc(normalizarRuc(cliente.getRuc()));
        if (cliente.getRuc() != null
                && !Objects.equals(actual.getRuc(), cliente.getRuc())
                && clienteRepository.existsByRuc(cliente.getRuc())) {

            throw new RecursoDuplicadoException(
                    "Ya existe otro cliente registrado con el RUC: " + cliente.getRuc()
            );
        }

        actual.setRuc(cliente.getRuc());
        actual.setRazonSocial(cliente.getRazonSocial());
        actual.setNombreComercial(cliente.getNombreComercial());
        actual.setNombreContacto(cliente.getNombreContacto());
        actual.setTelefono(cliente.getTelefono());
        if (cliente.getTelefonoAlternativo() != null) actual.setTelefonoAlternativo(cliente.getTelefonoAlternativo());
        actual.setCorreo(cliente.getCorreo());
        actual.setDireccion(cliente.getDireccion());
        actual.setActivo(cliente.getActivo());
        if (opciones != null) guardarOpciones(actual, opciones);

        return clienteRepository.save(actual);
    }

    @Transactional(readOnly = true)
    public ClienteOpcionesDTO consultarOpciones(Long id) {
        buscarClientePorId(id);
        var filas = opcionesRepository.findByClienteIdOrderByIdAsc(id);
        return new ClienteOpcionesDTO(
                filas.stream().filter(o -> o.getTipo() == Tipo.CONTACTO).map(ClienteOpcionesDTO.Contacto::desde).toList(),
                filas.stream().filter(o -> o.getTipo() == Tipo.DIRECCION).map(ClienteOpcionesDTO.Direccion::desde).toList());
    }

    private void guardarOpciones(Cliente cliente, ClienteOpcionesDTO opciones) {
        if (opciones.contactos().stream().filter(ClienteOpcionesDTO.Contacto::predeterminada).count() > 1
                || opciones.direcciones().stream().filter(ClienteOpcionesDTO.Direccion::predeterminada).count() > 1) {
            throw new IllegalArgumentException("Elige como máximo un contacto y una dirección por defecto.");
        }
        Map<Long, ClienteOpcion> restantes = new HashMap<>();
        opcionesRepository.findByClienteIdOrderByIdAsc(cliente.getId())
                .forEach(opcion -> restantes.put(opcion.getId(), opcion));
        for (var datos : opciones.contactos()) {
            var contacto = opcion(cliente, restantes, datos.id(), Tipo.CONTACTO);
            contacto.actualizar(datos.nombre(), datos.telefono(), datos.telefonoAlternativo(), datos.correo(),
                    null, datos.predeterminada());
            opcionesRepository.save(contacto);
        }
        for (var datos : opciones.direcciones()) {
            var direccion = opcion(cliente, restantes, datos.id(), Tipo.DIRECCION);
            direccion.actualizar(datos.nombre(), null, null, null, datos.direccion().strip(), datos.predeterminada());
            opcionesRepository.save(direccion);
        }
        opcionesRepository.deleteAll(restantes.values());
    }

    private ClienteOpcion opcion(Cliente cliente, Map<Long, ClienteOpcion> restantes, Long id, Tipo tipo) {
        if (id == null) return new ClienteOpcion(cliente, tipo);
        ClienteOpcion existente = restantes.remove(id);
        if (existente == null || existente.getTipo() != tipo) {
            throw new IllegalArgumentException("El contacto o la dirección no pertenece a este cliente o está duplicado.");
        }
        return existente;
    }

    private String normalizarRuc(String ruc) {
        if (ruc == null || ruc.isBlank()) return null;
        String normalizado = ruc.strip();
        if (!normalizado.matches("[0-9]{11}")) {
            throw new IllegalArgumentException("El RUC debe tener 11 dígitos");
        }
        return normalizado;
    }


}

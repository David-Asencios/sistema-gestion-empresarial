
package com.gestioncomercial.backend.service;

import com.gestioncomercial.backend.dto.CotizacionAdjuntaRequestDTO;
import com.gestioncomercial.backend.dto.CotizacionMapper;
import com.gestioncomercial.backend.entity.PdfCotizacionAdjunto;
import com.gestioncomercial.backend.repository.PdfCotizacionAdjuntoRepository;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import com.gestioncomercial.backend.entity.Cliente;
import com.gestioncomercial.backend.entity.ClienteOpcion;
import com.gestioncomercial.backend.entity.ClienteOpcion.Tipo;
import com.gestioncomercial.backend.entity.Cotizacion;
import com.gestioncomercial.backend.entity.DetalleCotizacion;
import com.gestioncomercial.backend.entity.EstadoCotizacion;
import com.gestioncomercial.backend.entity.SeleccionClienteCotizacion;
import com.gestioncomercial.backend.exception.RecursoNoEncontradoException;
import com.gestioncomercial.backend.repository.CotizacionRepository;
import com.gestioncomercial.backend.repository.DetalleCotizacionRepository;
import com.gestioncomercial.backend.repository.ClienteRepository;
import com.gestioncomercial.backend.repository.ClienteOpcionRepository;
import com.gestioncomercial.backend.repository.SecuenciaCotizacionRepository;
import com.gestioncomercial.backend.seguimiento.SeguimientoService;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

@Service
public class CotizacionService {

    private final CotizacionRepository cotizacionRepository;
    private final ClienteRepository clienteRepository;
    private final ClienteOpcionRepository opcionesCliente;
    private final DetalleCotizacionRepository detalleCotizacionRepository;
    private final SecuenciaCotizacionRepository secuenciaRepository;
    private final SeguimientoService seguimientoService;
    private final CotizacionPdfService pdfService;
    private final PdfCotizacionAdjuntoRepository adjuntos;

    public CotizacionService(
            CotizacionRepository cotizacionRepository,
            ClienteRepository clienteRepository,
            ClienteOpcionRepository opcionesCliente,
            DetalleCotizacionRepository detalleCotizacionRepository,
            SecuenciaCotizacionRepository secuenciaRepository,
            SeguimientoService seguimientoService,
            CotizacionPdfService pdfService, PdfCotizacionAdjuntoRepository adjuntos) {

        this.cotizacionRepository = cotizacionRepository;
        this.clienteRepository = clienteRepository;
        this.opcionesCliente = opcionesCliente;
        this.detalleCotizacionRepository = detalleCotizacionRepository;
        this.secuenciaRepository = secuenciaRepository;
        this.seguimientoService = seguimientoService;
        this.pdfService = pdfService;
        this.adjuntos = adjuntos;
    }

    public List<Cotizacion> listarCotizaciones() {
        return cotizacionRepository.listarConCliente();
    }

    public Page<Cotizacion> buscarCotizaciones(String codigo, Long clienteId, String cliente,
            EstadoCotizacion estado, LocalDate fechaDesde, LocalDate fechaHasta,
            int pagina, int tamano, String orden, String direccion) {
        if (clienteId != null && clienteId <= 0) {
            throw new IllegalArgumentException("El ID de cliente debe ser positivo");
        }
        if (fechaDesde != null && fechaHasta != null && fechaDesde.isAfter(fechaHasta)) {
            throw new IllegalArgumentException("La fecha desde no puede ser posterior a la fecha hasta");
        }
        var solicitud = ConsultaPaginada.pagina(pagina, tamano, orden, direccion,
                Set.of("id", "codigo", "fechaEmision", "fechaVencimiento", "estado", "subtotal", "igv", "total"));
        return cotizacionRepository.buscar(ConsultaPaginada.patron(codigo), clienteId,
                ConsultaPaginada.patron(cliente), estado, fechaDesde, fechaHasta, solicitud);
    }

    public Cotizacion buscarCotizacionPorId(Long id) {
        return cotizacionRepository.buscarPorIdConCliente(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Cotización no encontrada con ID: " + id));
    }

    @Transactional
    public Cotizacion guardarCotizacion(Cotizacion cotizacion) {
        cotizacion.setVersion(null);

        asignarCliente(cotizacion, null);
        resolverSeleccionCliente(cotizacion, null);
        cotizacion.setAsunto(normalizarTexto(cotizacion.getAsunto()));
        cotizacion.setAlcanceServicio(normalizarAlcances(cotizacion.getAlcanceServicio()));

        if (cotizacion.getFechaEmision() == null) {
            cotizacion.setFechaEmision(LocalDate.now(ZoneId.of("America/Lima")));
        }

        if (cotizacion.getVigenciaDias() == null) {
            cotizacion.setVigenciaDias(15);
        }

        if (cotizacion.getVigenciaDias() <= 0) {
            throw new IllegalArgumentException(
                    "La vigencia debe ser mayor a cero días");
        }

        cotizacion.setFechaVencimiento(
                cotizacion.getFechaEmision()
                        .plusDays(cotizacion.getVigenciaDias())
        );

        cotizacion.setEstado(EstadoCotizacion.BORRADOR);

        cotizacion.setSubtotal(BigDecimal.ZERO);
        cotizacion.setIgv(BigDecimal.ZERO);
        cotizacion.setTotal(BigDecimal.ZERO);

        cotizacion.setCodigo(generarCodigoCotizacion());
        return cotizacionRepository.save(cotizacion);
    }

    @Transactional
    public Cotizacion actualizarCotizacion(Long id, Cotizacion cotizacion) {

        Cotizacion existente = bloquearCotizacion(id);
        VersionEdicion.comprobar(cotizacion.getVersion(), existente.getVersion());

        if (existente.getEstado() != EstadoCotizacion.BORRADOR) {
            throw new IllegalArgumentException(
                    "Solo se pueden actualizar cotizaciones en estado BORRADOR"
            );
        }

        asignarCliente(cotizacion, existente.getCliente().getId());
        resolverSeleccionCliente(cotizacion, existente);

        // Actualizar fecha de emisión
        if (cotizacion.getFechaEmision() != null) {
            existente.setFechaEmision(cotizacion.getFechaEmision());
        }

        // Actualizar vigencia
        Integer vigencia = cotizacion.getVigenciaDias() != null
                ? cotizacion.getVigenciaDias()
                : existente.getVigenciaDias();

        if (vigencia <= 0) {
            throw new IllegalArgumentException(
                    "La vigencia debe ser mayor a cero días"
            );
        }

        existente.setVigenciaDias(vigencia);

        // Calcular nuevamente la fecha de vencimiento
        existente.setFechaVencimiento(
                existente.getFechaEmision().plusDays(vigencia)
        );

        // Actualizar alcances y consideraciones
        existente.setAlcanceServicio(normalizarAlcances(cotizacion.getAlcanceServicio()));

        existente.setCliente(cotizacion.getCliente());
        existente.setSeleccionCliente(cotizacion.getSeleccionCliente());
        existente.setAsunto(normalizarTexto(cotizacion.getAsunto()));

        cotizacionRepository.save(existente);
        return buscarCotizacionPorId(id);
    }

    @Transactional
    public Cotizacion actualizarEstadoCotizacion(
            Long id, EstadoCotizacion nuevoEstado) {

        Cotizacion cotizacion = bloquearCotizacion(id);

        if (nuevoEstado == null) {
            throw new IllegalArgumentException(
                    "Debe indicar el nuevo estado de la cotización");
        }

        EstadoCotizacion estadoActual = cotizacion.getEstado();

        boolean transicionPermitida = switch (estadoActual) {
            case BORRADOR -> nuevoEstado == EstadoCotizacion.ENVIADA;

            case ENVIADA ->
                    nuevoEstado == EstadoCotizacion.ACEPTADA
                            || nuevoEstado == EstadoCotizacion.RECHAZADA
                            || nuevoEstado == EstadoCotizacion.VENCIDA;

            case ACEPTADA, RECHAZADA, VENCIDA -> false;
        };

        if (!transicionPermitida) {
            throw new IllegalArgumentException(
                    "No se permite cambiar el estado de "
                            + estadoActual + " a " + nuevoEstado);
        }

        validarCondicionesDelEstado(cotizacion, nuevoEstado);
        if (nuevoEstado == EstadoCotizacion.ENVIADA) archivarEmision(cotizacion);
        cotizacion.setEstado(nuevoEstado);
        seguimientoService.cerrarPorEstado(cotizacion, nuevoEstado);

        cotizacionRepository.save(cotizacion);
        return buscarCotizacionPorId(id);
    }

    @Transactional
    public Cotizacion guardarAdjunta(Long id, CotizacionAdjuntaRequestDTO datos, MultipartFile archivo) {
        var entrada = CotizacionMapper.toEntity(datos.cotizacion());
        var cotizacion = id == null ? guardarCotizacion(entrada) : actualizarCotizacion(id, entrada);
        if (!datos.pdfAdjunto()) {
            if (archivo != null) throw new IllegalArgumentException("Selecciona Adjuntar PDF para subir el archivo.");
            if (cotizacion.isPdfAdjunto()) {
                adjuntos.deleteById(cotizacion.getId());
                cotizacion.setPdfAdjunto(false);
                cotizacion.setNombrePdf(null);
                cotizacion.setReferenciaPdf(null);
                cotizacion.setSubtotal(BigDecimal.ZERO);
                cotizacion.setIgv(BigDecimal.ZERO);
                cotizacion.setTotal(BigDecimal.ZERO);
            }
            return cotizacion;
        }
        if (detalleCotizacionRepository.existsByCotizacionId(cotizacion.getId())) {
            throw new IllegalArgumentException("Quita los ítems antes de adjuntar una propuesta en PDF.");
        }
        if (datos.subtotal() == null || datos.igv() == null || datos.total() == null
                || datos.subtotal().add(datos.igv()).compareTo(datos.total()) != 0) {
            throw new IllegalArgumentException("El total debe ser igual al subtotal más el IGV.");
        }
        if (archivo != null) {
            byte[] contenido = validarPdf(archivo);
            var adjunto = adjuntos.findById(cotizacion.getId()).orElse(null);
            if (adjunto == null) adjuntos.save(new PdfCotizacionAdjunto(cotizacion, contenido));
            else adjunto.setContenido(contenido);
            String nombre = archivo.getOriginalFilename();
            nombre = nombre == null ? "propuesta.pdf" : nombre.replace('\\', '/');
            nombre = nombre.substring(nombre.lastIndexOf('/') + 1);
            if (nombre.length() > 200) nombre = nombre.substring(nombre.length() - 200);
            cotizacion.setNombrePdf(nombre);
        }
        cotizacion.setPdfAdjunto(true);
        cotizacion.setReferenciaPdf(normalizarTexto(datos.referenciaPdf()));
        cotizacion.setSubtotal(datos.subtotal());
        cotizacion.setIgv(datos.igv());
        cotizacion.setTotal(datos.total());
        return cotizacionRepository.save(cotizacion);
    }

    private byte[] validarPdf(MultipartFile archivo) {
        if (archivo.isEmpty() || archivo.getSize() > 15L * 1024 * 1024) {
            throw new IllegalArgumentException("Adjunta un PDF de hasta 15 MB.");
        }
        try {
            byte[] contenido = archivo.getBytes();
            if (contenido.length < 5 || !new String(contenido, 0, 5, java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF-")) {
                throw new IllegalArgumentException("El archivo debe ser un PDF válido.");
            }
            try (PDDocument pdf = PDDocument.load(contenido)) {
                if (pdf.isEncrypted() || pdf.getNumberOfPages() < 1) {
                    throw new IllegalArgumentException("El PDF debe tener páginas y permitir su lectura sin contraseña.");
                }
            }
            return contenido;
        } catch (IOException ex) {
            throw new IllegalArgumentException("No se pudo leer el PDF. Revisa el archivo.");
        }
    }

    private void archivarEmision(Cotizacion cotizacion) {
        if (cotizacion.isPdfAdjunto()) {
            if (cotizacion.getNombrePdf() == null || !adjuntos.existsById(cotizacion.getId())) {
                throw new IllegalArgumentException("Adjunta el PDF antes de emitir la cotización.");
            }
            cotizacion.guardarDatosDeEmision();
            pdfService.archivar(cotizacion, List.of());
            return;
        }
        var detalles = detalleCotizacionRepository.listarPorCodigoCotizacion(cotizacion.getCodigo());
        if (detalles.isEmpty()) {
            throw new IllegalArgumentException("No se puede enviar una cotización sin detalles");
        }
        if (detalles.stream().anyMatch(detalle -> detalle.requiereDatosAlquiler() && detalle.getDiasAlquiler() == null)) {
            throw new IllegalArgumentException("Completa equipos y días en los ítems de alquiler antes de enviar.");
        }
        cotizacion.guardarDatosDeEmision();
        pdfService.archivar(cotizacion, detalles);
    }

    private void validarCondicionesDelEstado(Cotizacion cotizacion, EstadoCotizacion nuevoEstado) {
        if (nuevoEstado == EstadoCotizacion.ENVIADA
                || nuevoEstado == EstadoCotizacion.ACEPTADA
                || nuevoEstado == EstadoCotizacion.VENCIDA) {
            LocalDate vencimiento = cotizacion.getFechaVencimiento();
            if (vencimiento == null) {
                throw new IllegalArgumentException("La cotización debe tener una fecha de vencimiento");
            }
            // La cotización conserva su vigencia durante toda la fecha de vencimiento.
            boolean vencida = vencimiento.isBefore(LocalDate.now(ZoneId.of("America/Lima")));
            if (nuevoEstado == EstadoCotizacion.VENCIDA && !vencida) {
                throw new IllegalArgumentException("La cotización todavía está vigente");
            }
            if (nuevoEstado != EstadoCotizacion.VENCIDA && vencida) {
                throw new IllegalArgumentException("No se puede enviar ni aceptar una cotización vencida");
            }
        }
    }

    @Transactional
    public void eliminarCotizacion(Long id) {
        Cotizacion cotizacion = bloquearCotizacion(id);

        if (cotizacion.getEstado() != EstadoCotizacion.BORRADOR) {
            throw new IllegalArgumentException(
                    "Solo se pueden eliminar cotizaciones en estado BORRADOR"
            );
        }

        if (detalleCotizacionRepository.existsByCotizacionId(id)) {
            throw new IllegalArgumentException(
                    "No se puede eliminar la cotización porque tiene detalles asociados"
            );
        }

        cotizacionRepository.delete(cotizacion);
    }

    @Transactional
    public Cotizacion actualizarComentarioInterno(Long id, String comentario, Long version) {
        Cotizacion cotizacion = bloquearCotizacion(id);
        VersionEdicion.comprobar(version, cotizacion.getVersion());
        cotizacion.setComentarioInterno(normalizarTexto(comentario));
        return buscarCotizacionPorId(id);
    }

    private void asignarCliente(Cotizacion cotizacion, Long clienteActual) {
        if (cotizacion == null || cotizacion.getCliente() == null || cotizacion.getCliente().getId() == null) {
            throw new IllegalArgumentException("Debe indicar un cliente");
        }
        Long id = cotizacion.getCliente().getId();
        Cliente cliente = clienteRepository.findById(id).orElseThrow(() ->
                new RecursoNoEncontradoException("Cliente no encontrado con ID: " + id));
        if (!id.equals(clienteActual) && !Boolean.TRUE.equals(cliente.getActivo())) {
            throw new IllegalArgumentException("Selecciona un cliente activo");
        }
        cotizacion.setCliente(cliente);
    }

    private void resolverSeleccionCliente(Cotizacion cotizacion, Cotizacion anterior) {
        Long clienteId = cotizacion.getCliente().getId();
        boolean mismoCliente = anterior != null && clienteId.equals(anterior.getCliente().getId());
        var previa = mismoCliente ? anterior.getSeleccionCliente() : null;
        var solicitada = cotizacion.getSeleccionCliente();
        var opciones = opcionesCliente.findByClienteIdOrderByIdAsc(clienteId);
        Long contactoId = elegirOpcion(solicitada == null ? null : solicitada.contactoId(),
                previa == null ? null : previa.contactoId(), mismoCliente, opciones, Tipo.CONTACTO);
        Long direccionId = elegirOpcion(solicitada == null ? null : solicitada.direccionId(),
                previa == null ? null : previa.direccionId(), mismoCliente, opciones, Tipo.DIRECCION);
        var contacto = buscarOpcion(opciones, contactoId, previa == null ? null : previa.contactoId(), Tipo.CONTACTO);
        var direccion = buscarOpcion(opciones, direccionId, previa == null ? null : previa.direccionId(), Tipo.DIRECCION);
        cotizacion.setSeleccionCliente(new SeleccionClienteCotizacion(contactoId, direccionId,
                contacto != null ? contacto.getNombre() : contactoId > 0 ? previa.contacto() : null,
                contacto != null ? telefonoContacto(contacto) : contactoId > 0 ? previa.telefono() : null,
                contacto != null ? contacto.getCorreo() : contactoId > 0 ? previa.correo() : null,
                direccion != null ? direccion.getDireccion() : direccionId > 0 ? previa.direccion() : null));
    }

    private Long elegirOpcion(Long solicitada, Long previa, boolean mismoCliente, List<ClienteOpcion> opciones, Tipo tipo) {
        if (solicitada != null) return solicitada;
        if (mismoCliente) return previa == null ? 0L : previa;
        return opciones.stream().filter(o -> o.getTipo() == tipo && o.isPredeterminada())
                .findFirst().map(ClienteOpcion::getId).orElse(0L);
    }

    private ClienteOpcion buscarOpcion(List<ClienteOpcion> opciones, Long id, Long anterior, Tipo tipo) {
        if (id == 0) return null;
        var opcion = opciones.stream().filter(o -> o.getTipo() == tipo && id.equals(o.getId())).findFirst();
        if (opcion.isEmpty() && !Objects.equals(id, anterior)) {
            throw new IllegalArgumentException(tipo == Tipo.CONTACTO
                    ? "El contacto no pertenece al cliente seleccionado." : "La dirección no pertenece al cliente seleccionado.");
        }
        return opcion.orElse(null);
    }

    private String telefonoContacto(ClienteOpcion contacto) {
        String telefono = contacto.getTelefono();
        return telefono == null || telefono.isBlank() ? contacto.getTelefonoAlternativo() : telefono;
    }

    private String normalizarTexto(String texto) {
        return texto == null || texto.isBlank() ? null : texto.strip();
    }

    private String normalizarAlcances(String texto) {
        String normalizado = TextoEnriquecido.normalizar(texto);
        if (TextoEnriquecido.longitudTexto(normalizado) > 50000) {
            throw new IllegalArgumentException("Los alcances admiten hasta 50000 caracteres de texto.");
        }
        return normalizado;
    }

    private String generarCodigoCotizacion() {
        var secuencia = secuenciaRepository.obtenerParaActualizar().orElseThrow(() ->
                new IllegalStateException("Debe inicializar la secuencia de cotizaciones con el script 002"));
        return String.format(Locale.ROOT, "COT-%05d", secuencia.siguienteNumero());
    }

    private Cotizacion bloquearCotizacion(Long id) {
        return cotizacionRepository.buscarPorIdParaActualizar(id).orElseThrow(() ->
                new RecursoNoEncontradoException("Cotización no encontrada con ID: " + id));
    }

    public Cotizacion buscarPorCodigo(String codigo) {
        return cotizacionRepository.buscarPorCodigoConCliente(codigo)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Cotización no encontrada con código: " + codigo
                ));
    }

}

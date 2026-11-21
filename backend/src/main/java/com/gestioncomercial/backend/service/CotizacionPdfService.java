package com.gestioncomercial.backend.service;

import com.gestioncomercial.backend.entity.Cotizacion;
import com.gestioncomercial.backend.repository.PdfCotizacionAdjuntoRepository;
import com.gestioncomercial.backend.entity.DetalleCotizacion;
import com.gestioncomercial.backend.entity.PdfCotizacionEmitida;
import com.gestioncomercial.backend.exception.RecursoNoEncontradoException;
import com.gestioncomercial.backend.repository.CotizacionRepository;
import com.gestioncomercial.backend.repository.DetalleCotizacionRepository;
import com.gestioncomercial.backend.repository.PdfCotizacionEmitidaRepository;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;

import org.springframework.stereotype.Service;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.annotation.Transactional;
import org.thymeleaf.context.Context;
import org.thymeleaf.TemplateEngine;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

@Service
public class CotizacionPdfService {

    private final CotizacionRepository cotizacionRepository;
    private final DetalleCotizacionRepository detalleRepository;
    private final PdfCotizacionEmitidaRepository pdfEmitidos;
    private final PdfCotizacionAdjuntoRepository adjuntos;
    private final TemplateEngine templateEngine;
    private final String logoDataUri;

    public CotizacionPdfService(
            CotizacionRepository cotizacionRepository,
            DetalleCotizacionRepository detalleRepository,
            PdfCotizacionEmitidaRepository pdfEmitidos,
            TemplateEngine templateEngine, PdfCotizacionAdjuntoRepository adjuntos) {

        this.cotizacionRepository = cotizacionRepository;
        this.detalleRepository = detalleRepository;
        this.pdfEmitidos = pdfEmitidos;
        this.adjuntos = adjuntos;
        this.templateEngine = templateEngine;
        this.logoDataUri = cargarLogo();
    }

    @Transactional(readOnly = true)
    public byte[] generarPdf(String codigo) {

        // 1. Buscar la cotización
        Cotizacion cotizacion = cotizacionRepository
                .buscarPorCodigoConCliente(codigo)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                "No existe una cotización con el código: " + codigo
                        )
                );

        if (cotizacion.tieneEmisionArchivada()) {
            return pdfEmitidos.findById(cotizacion.getId()).orElseThrow(() ->
                    new IllegalStateException("Falta el PDF archivado de la cotización " + codigo)).getContenido();
        }
        return renderizar(cotizacion, detalleRepository.listarPorCodigoCotizacion(codigo));
    }

    void archivar(Cotizacion cotizacion, List<DetalleCotizacion> detalles) {
        pdfEmitidos.save(new PdfCotizacionEmitida(cotizacion, renderizar(cotizacion, detalles)));
    }

    private byte[] renderizar(Cotizacion cotizacion, List<DetalleCotizacion> detalles) {
        if (cotizacion.isPdfAdjunto()) {
            return adjuntos.findById(cotizacion.getId()).orElseThrow(() ->
                    new IllegalArgumentException("Todavía no se adjuntó el PDF de la propuesta.")).getContenido();
        }
        Context context = new Context(Locale.forLanguageTag("es-PE"));

        BigDecimal descuentoTotal = detalles.stream()
                .map(DetalleCotizacion::getDescuentoTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        context.setVariable("descuentoTotal", descuentoTotal);
        context.setVariable("subtotalBruto", cotizacion.getSubtotal().add(descuentoTotal));
        context.setVariable("cotizacion", cotizacion);
        context.setVariable("clientePdf", cotizacion.datosClienteDocumento());
        context.setVariable("detalles", detalles);
        context.setVariable("logoDataUri", logoDataUri);
        context.setVariable("alcanceHtml", TextoEnriquecido.htmlParaPdf(cotizacion.getAlcanceServicio()));

        // 4. Procesar la plantilla HTML con Thymeleaf
        String html = templateEngine.process("cotizacion", context);

        // 5. Convertir el HTML en PDF
        try (ByteArrayOutputStream outputStream =
                     new ByteArrayOutputStream()) {

            PdfRendererBuilder builder = new PdfRendererBuilder();

            builder.useFastMode();
            builder.withHtmlContent(html, null);
            builder.toStream(outputStream);
            builder.run();

            return outputStream.toByteArray();

        } catch (Exception e) {
            throw new IllegalStateException(
                    "Error al generar el PDF de la cotización: " + cotizacion.getCodigo(),
                    e
            );
        }
    }

    private static String cargarLogo() {
        // El recurso se empaqueta en el JAR; el PDF no depende de rutas locales ni de un servidor HTTP.
        try (InputStream logo = new ClassPathResource("static/images/logo-incovec.png").getInputStream()) {
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(logo.readAllBytes());
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo cargar el logo de INCOVEC para las cotizaciones", ex);
        }
    }
}

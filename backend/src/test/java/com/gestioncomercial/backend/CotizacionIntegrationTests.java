package com.gestioncomercial.backend;

import com.gestioncomercial.backend.entity.*;
import com.gestioncomercial.backend.entity.DetalleCotizacion.TipoDescuento;
import com.gestioncomercial.backend.repository.*;
import com.gestioncomercial.backend.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:gestion_comercial_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class CotizacionIntegrationTests {
    @Autowired ClienteRepository clientes;
    @Autowired CotizacionRepository cotizaciones;
    @Autowired DetalleCotizacionRepository detalles;
    @Autowired ServicioRepository servicios;
    @Autowired ProductoRepository productos;
    @Autowired CotizacionService cotizacionService;
    @Autowired DetalleCotizacionService detalleService;
    @Autowired CotizacionPdfService pdfService;
    @Autowired MockMvc mvc;

    private Cotizacion cotizacion;
    private Cliente cliente;
    private Servicio servicio;
    private Producto producto;

    @BeforeEach
    void prepararBaseAislada() {
        detalles.deleteAll();
        cotizaciones.deleteAll();
        clientes.deleteAll();
        servicios.deleteAll();
        productos.deleteAll();
        cliente = new Cliente();
        cliente.setRazonSocial("Cliente de pruebas");
        cliente.setNombreContacto("Contacto de pruebas");
        cliente.setRuc("20123456789");
        cliente.setCorreo("prueba@example.com");
        cliente.setTelefono("999999999");
        cliente.setDireccion("Lima, Perú");
        cliente = clientes.save(cliente);
        servicio = new Servicio();
        servicio.setNombre("Alquiler por día");
        servicio.setPrecioReferencial(new BigDecimal("180.00"));
        servicio = servicios.save(servicio);
        producto = new Producto();
        producto.setNombre("Equipo");
        producto.setPrecioReferencial(new BigDecimal("180.00"));
        producto = productos.save(producto);
        cotizacion = nuevaCotizacion();
    }

    private Cotizacion nuevaCotizacion() {
        Cotizacion nueva = new Cotizacion();
        nueva.setCliente(cliente);
        nueva.setFechaEmision(LocalDate.now());
        nueva.setVigenciaDias(30);
        nueva.setAlcanceServicio("Alquiler durante siete días.\nIncluye verificación del equipo.");
        return cotizacionService.guardarCotizacion(nueva);
    }

    private DetalleCotizacion detalle(TipoDescuento tipo, String valor) {
        DetalleCotizacion detalle = new DetalleCotizacion();
        detalle.setCotizacion(cotizacion);
        detalle.setServicio(servicio);
        detalle.setDescripcion("Alquiler de equipo por siete días");
        detalle.setCantidad(new BigDecimal("7.00"));
        detalle.setPrecioUnitario(new BigDecimal("180.00"));
        detalle.setTipoDescuento(tipo);
        detalle.setValorDescuento(valor == null ? null : new BigDecimal(valor));
        return detalle;
    }

    @ParameterizedTest
    @CsvSource({
            "NINGUNO,0,0,1260", "MONTO,30,210,1050", "PORCENTAJE,10,126,1134",
            "MONTO,180,1260,0", "PORCENTAJE,100,1260,0", "PORCENTAJE,0,0,1260"
    })
    void calculaDescuentosYTotales(TipoDescuento tipo, String valor, String descuento, String subtotal) {
        DetalleCotizacion guardado = detalleService.guardarDetalle(detalle(tipo, valor));
        assertThat(guardado.getDescuentoTotal()).isEqualByComparingTo(descuento);
        assertThat(guardado.getSubtotal()).isEqualByComparingTo(subtotal);
        Cotizacion actual = cotizacionService.buscarCotizacionPorId(cotizacion.getId());
        assertThat(actual.getSubtotal()).isEqualByComparingTo(subtotal);
        BigDecimal igv = new BigDecimal(subtotal).multiply(new BigDecimal("0.18"))
                .setScale(2, java.math.RoundingMode.HALF_UP);
        assertThat(actual.getIgv()).isEqualByComparingTo(igv);
        assertThat(actual.getTotal()).isEqualByComparingTo(new BigDecimal(subtotal).add(igv));
        assertThat(servicios.findById(servicio.getId()).orElseThrow().getPrecioReferencial())
                .isEqualByComparingTo("180");
    }

    @ParameterizedTest
    @CsvSource({"MONTO,-1", "MONTO,180.01", "PORCENTAJE,-0.01", "PORCENTAJE,100.01", "NINGUNO,1"})
    void rechazaDescuentosInvalidosSinPersistir(TipoDescuento tipo, String valor) {
        assertThatThrownBy(() -> detalleService.guardarDetalle(detalle(tipo, valor)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(detalles.count()).isZero();
        assertThat(cotizaciones.findById(cotizacion.getId()).orElseThrow().getTotal()).isZero();
    }

    @Test
    void aplicaValoresPredeterminadosYSobrescribeCalculosRecibidos() {
        DetalleCotizacion entrada = detalle(null, null);
        entrada.setDescuentoUnitario(new BigDecimal("100"));
        entrada.setDescuentoTotal(new BigDecimal("700"));
        entrada.setSubtotal(BigDecimal.ONE);
        DetalleCotizacion guardado = detalleService.guardarDetalle(entrada);
        assertThat(guardado.getTipoDescuento()).isEqualTo(TipoDescuento.NINGUNO);
        assertThat(guardado.getValorDescuento()).isZero();
        assertThat(guardado.getDescuentoUnitario()).isZero();
        assertThat(guardado.getDescuentoTotal()).isZero();
        assertThat(guardado.getSubtotal()).isEqualByComparingTo("1260");
    }

    @Test
    void exigeValorCuandoSeSolicitaDescuento() {
        assertThatThrownBy(() -> detalleService.guardarDetalle(detalle(TipoDescuento.MONTO, null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void calculaProductoYConservaFotografiaDelDetalle() {
        DetalleCotizacion entrada = detalle(TipoDescuento.PORCENTAJE, "10");
        entrada.setServicio(null);
        entrada.setProducto(producto);
        Long id = detalleService.guardarDetalle(entrada).getId();
        producto.setPrecioReferencial(new BigDecimal("250"));
        productos.save(producto);
        DetalleCotizacion actual = detalleService.buscarDetallePorId(id);
        assertThat(actual.getPrecioUnitario()).isEqualByComparingTo("180");
        assertThat(actual.getDescuentoTotal()).isEqualByComparingTo("126");
        assertThat(actual.getSubtotal()).isEqualByComparingTo("1134");
    }

    @Test
    void actualizaDescuentoYEliminacionRecalculaTotales() {
        Long id = detalleService.guardarDetalle(detalle(TipoDescuento.MONTO, "30")).getId();
        DetalleCotizacion actual = detalleService.actualizarDetalleCotizacion(id, detalle(TipoDescuento.PORCENTAJE, "10"));
        assertThat(actual.getTipoDescuento()).isEqualTo(TipoDescuento.PORCENTAJE);
        assertThat(actual.getValorDescuento()).isEqualByComparingTo("10");
        assertThat(actual.getSubtotal()).isEqualByComparingTo("1134");
        assertThat(cotizacionService.buscarCotizacionPorId(cotizacion.getId()).getTotal())
                .isEqualByComparingTo("1338.12");
        detalleService.eliminarDetalle(id);
        assertThat(cotizacionService.buscarCotizacionPorId(cotizacion.getId()).getTotal()).isZero();
    }

    @Test
    void moverDetalleRecalculaAmbasCotizaciones() {
        Long id = detalleService.guardarDetalle(detalle(TipoDescuento.MONTO, "30")).getId();
        Cotizacion destino = nuevaCotizacion();
        DetalleCotizacion entrada = detalle(TipoDescuento.MONTO, "30");
        entrada.setCotizacion(destino);
        detalleService.actualizarDetalleCotizacion(id, entrada);
        assertThat(cotizacionService.buscarCotizacionPorId(cotizacion.getId()).getTotal()).isZero();
        assertThat(cotizacionService.buscarCotizacionPorId(destino.getId()).getTotal()).isEqualByComparingTo("1239");
    }

    @Test
    void cotizacionEnviadaImpideCrearActualizarYEliminarDetalles() {
        Long id = detalleService.guardarDetalle(detalle(TipoDescuento.MONTO, "30")).getId();
        cotizacionService.actualizarEstadoCotizacion(cotizacion.getId(), EstadoCotizacion.ENVIADA);
        assertThatThrownBy(() -> detalleService.guardarDetalle(detalle(TipoDescuento.MONTO, "30")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> detalleService.actualizarDetalleCotizacion(id, detalle(TipoDescuento.MONTO, "40")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> detalleService.eliminarDetalle(id)).isInstanceOf(IllegalArgumentException.class);
        assertThat(detalleService.buscarDetallePorId(id).getDescuentoTotal()).isEqualByComparingTo("210");
    }

    @Test
    void redondeaPorUnidadYMantieneBrutoMenosDescuentoIgualAlImporte() {
        DetalleCotizacion entrada = detalle(TipoDescuento.PORCENTAJE, "33.33");
        entrada.setPrecioUnitario(new BigDecimal("0.05"));
        entrada.setCantidad(new BigDecimal("1.50"));
        DetalleCotizacion actual = detalleService.guardarDetalle(entrada);
        assertThat(actual.getDescuentoUnitario()).isEqualByComparingTo("0.02");
        assertThat(actual.getDescuentoTotal()).isEqualByComparingTo("0.03");
        assertThat(actual.getSubtotal()).isEqualByComparingTo("0.05");
    }

    @Test
    void rechazaPrecisionExcesivaYDesbordamientoConRollback() {
        DetalleCotizacion entrada = detalle(TipoDescuento.MONTO, "0.001");
        assertThatThrownBy(() -> detalleService.guardarDetalle(entrada)).isInstanceOf(IllegalArgumentException.class);
        entrada.setValorDescuento(BigDecimal.ZERO);
        entrada.setCantidad(new BigDecimal("99999999.99"));
        entrada.setPrecioUnitario(new BigDecimal("9999999999.99"));
        assertThatThrownBy(() -> detalleService.guardarDetalle(entrada)).isInstanceOf(IllegalArgumentException.class);
        entrada.setCantidad(BigDecimal.ONE);
        // La línea cabe en DECIMAL(12,2), pero el total con IGV no: debe revertirse toda la transacción.
        assertThatThrownBy(() -> detalleService.guardarDetalle(entrada)).isInstanceOf(IllegalArgumentException.class);
        assertThat(detalles.count()).isZero();
    }

    private String jsonDetalle(String extra) {
        return """
                {"cotizacion":{"id":%d},"servicio":{"id":%d},
                 "descripcion":"Alquiler de equipo","cantidad":7,"precioUnitario":180,
                 "tipoDescuento":"MONTO","valorDescuento":30%s}
                """.formatted(cotizacion.getId(), servicio.getId(), extra);
    }

    @Test
    void contratoHttpConservaReferenciasYCalculaEnServidor() throws Exception {
        mvc.perform(post("/api/detalles-cotizacion").contentType(MediaType.APPLICATION_JSON)
                        .content(jsonDetalle("")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subtotal").value(1050))
                .andExpect(jsonPath("$.descuentoTotal").value(210))
                .andExpect(jsonPath("$.cotizacion.total").value(1239))
                .andExpect(jsonPath("$.cotizacion.cliente.razonSocial").value("Cliente de pruebas"));
        mvc.perform(get("/api/cotizaciones/{id}", cotizacion.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1239));
        mvc.perform(get("/api/detalles-cotizacion/cotizacion/{codigo}", cotizacion.getCodigo()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].descuentoTotal").value(210));
    }

    @Test
    void validaHttpAntesDePersistir() throws Exception {
        for (String json : List.of(
                jsonDetalle("").replace("\"cantidad\":7", "\"cantidad\":0"),
                jsonDetalle("").replace("\"valorDescuento\":30", "\"valorDescuento\":181"),
                jsonDetalle("").replace("\"MONTO\"", "\"INVALIDO\""),
                jsonDetalle(",\"producto\":{\"id\":" + producto.getId() + "}"),
                jsonDetalle("").replace("\"cotizacion\":{\"id\":" + cotizacion.getId() + "}", "\"cotizacion\":null"),
                jsonDetalle("").replace("\"valorDescuento\":30", "\"valorDescuento\":0.001"))) {
            mvc.perform(post("/api/detalles-cotizacion").contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isBadRequest());
        }
        assertThat(detalles.count()).isZero();
    }

    @Test
    void camposCalculadosEnJsonNoControlanLaPersistencia() throws Exception {
        mvc.perform(post("/api/detalles-cotizacion").contentType(MediaType.APPLICATION_JSON)
                        .content(jsonDetalle(",\"id\":999999,\"subtotal\":1,\"descuentoTotal\":999,\"descuentoUnitario\":999")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subtotal").value(1050))
                .andExpect(jsonPath("$.descuentoTotal").value(210))
                .andExpect(jsonPath("$.descuentoUnitario").value(30));
        assertThat(detalles.existsById(999999L)).isFalse();
    }

    @Test
    void contratoCotizacionAplicaPredeterminadosYPreservaVigenciaAlActualizar() throws Exception {
        String cuerpo = "{\"cliente\":{\"id\":" + cliente.getId() + "}}";
        mvc.perform(post("/api/cotizaciones").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.vigenciaDias").value(15))
                .andExpect(jsonPath("$.estado").value("BORRADOR"))
                .andExpect(jsonPath("$.cliente.razonSocial").value("Cliente de pruebas"));
        mvc.perform(put("/api/cotizaciones/{id}", cotizacion.getId()).with(VersionesSolicitud.actual(mvc)).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isOk()).andExpect(jsonPath("$.vigenciaDias").value(30))
                .andExpect(jsonPath("$.fechaEmision").value(cotizacion.getFechaEmision().toString()));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void generaPdfConResumenEconomicoYVigenciaReal(boolean conDescuento) throws Exception {
        detalleService.guardarDetalle(detalle(conDescuento ? TipoDescuento.MONTO : TipoDescuento.NINGUNO,
                conDescuento ? "30" : "0"));
        byte[] pdf = mvc.perform(get("/api/cotizaciones/{codigo}/pdf", cotizacion.getCodigo()))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"" + cotizacion.getCodigo() + ".pdf\""))
                .andReturn().getResponse().getContentAsByteArray();
        try (PDDocument documento = PDDocument.load(pdf)) {
            String texto = new PDFTextStripper().getText(documento);
            assertThat(texto).contains("SUBTOTAL", "S/ 1260.00", "30 días", "DATOS BANCARIOS", "Entidad bancaria", "N.º de cuenta", "CCI");
            if (conDescuento) {
                assertThat(texto).contains("SUBTOTAL NETO", "S/ 210.00", "S/ 1050.00", "S/ 1239.00");
            } else {
                assertThat(texto.replaceAll("\\s+", " "))
                        .contains("SUBTOTAL S/ 1260.00", "DESCUENTO S/ 0.00",
                                "SUBTOTAL NETO S/ 1260.00", "IGV (18%) S/ 226.80", "TOTAL S/ 1486.80");
            }
            assertThat(documento.getNumberOfPages()).isEqualTo(1);
            comprobarLogo(documento);
            comprobarPaginacion(documento);
        }
        Path salida = Path.of("target", "pdf-verification");
        Files.createDirectories(salida);
        Files.write(salida.resolve(conDescuento ? "cotizacion-descuento.pdf" : "cotizacion-sin-descuento.pdf"), pdf);
    }

    @Test
    void permiteVerElPdfEnElNavegador() throws Exception {
        detalleService.guardarDetalle(detalle(TipoDescuento.NINGUNO, "0"));

        byte[] pdf = mvc.perform(get("/api/cotizaciones/{codigo}/pdf", cotizacion.getCodigo())
                        .param("vistaPrevia", "true"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", "inline; filename=\"" + cotizacion.getCodigo() + ".pdf\""))
                .andReturn().getResponse().getContentAsByteArray();

        try (PDDocument documento = PDDocument.load(pdf)) {
            assertThat(documento.getNumberOfPages()).isEqualTo(1);
        }
    }

    @Test
    void pdfInexistenteDevuelve404() throws Exception {
        mvc.perform(get("/api/cotizaciones/NO-EXISTE/pdf")).andExpect(status().isNotFound());
    }

    @Test
    void generaPdfDeVariasPaginasSinPerderConceptos() throws Exception {
        for (int i = 1; i <= 35; i++) {
            DetalleCotizacion entrada = detalle(TipoDescuento.MONTO, "30");
            entrada.setDescripcion("Concepto " + i + " - Alquiler de equipo con verificación y asistencia técnica");
            detalleService.guardarDetalle(entrada);
        }
        byte[] pdf = pdfService.generarPdf(cotizacion.getCodigo());
        try (PDDocument documento = PDDocument.load(pdf)) {
            String texto = new PDFTextStripper().getText(documento);
            assertThat(documento.getNumberOfPages()).isGreaterThan(1);
            comprobarLogo(documento);
            comprobarPaginacion(documento);
            assertThat(texto).contains("Concepto 1 -", "Concepto 35 -", "S/ 36750.00", "S/ 43365.00");
            PDFTextStripper pagina = new PDFTextStripper();
            pagina.setStartPage(2);
            pagina.setEndPage(2);
            assertThat(pagina.getText(documento)).contains("DESCUENTO");
            for (int numero = 1; numero <= documento.getNumberOfPages(); numero++) {
                pagina.setStartPage(numero);
                pagina.setEndPage(numero);
                assertThat(pagina.getText(documento)).contains("www.incovec.com");
            }
        }
        Path salida = Path.of("target", "pdf-verification");
        Files.createDirectories(salida);
        Files.write(salida.resolve("cotizacion-varias-paginas.pdf"), pdf);
    }

    @ParameterizedTest
    @ValueSource(ints = {12, 80})
    void alcancesExtensosFluyenYDatosBancariosPermanecenJuntos(int condiciones) throws Exception {
        StringBuilder alcance = new StringBuilder();
        for (int i = 1; i <= condiciones; i++) {
            alcance.append(String.format("Condición %03d: ", i))
                    .append("El servicio incluye la inspección técnica del equipo, la coordinación de acceso y la entrega del informe. ")
                    .append("El cliente facilitará las condiciones de seguridad y los permisos necesarios para realizar los trabajos.\n");
        }
        cotizacion.setAlcanceServicio(alcance.toString());
        cotizacion.setVersion(cotizaciones.findById(cotizacion.getId()).orElseThrow().getVersion());
        cotizacionService.actualizarCotizacion(cotizacion.getId(), cotizacion);
        detalleService.guardarDetalle(detalle(TipoDescuento.MONTO, "30"));
        byte[] pdf = pdfService.generarPdf(cotizacion.getCodigo());
        try (PDDocument documento = PDDocument.load(pdf)) {
            if (condiciones == 80) assertThat(documento.getNumberOfPages()).isGreaterThan(1);
            comprobarLogo(documento);
            comprobarPaginacion(documento);
            String completo = new PDFTextStripper().getText(documento);
            for (int i = 1; i <= condiciones; i++) {
                assertThat(completo).contains(String.format("Condición %03d:", i));
            }
            int paginaBancos = -1;
            int paginaUltimoAlcance = -1;
            PDFTextStripper pagina = new PDFTextStripper();
            for (int numero = 1; numero <= documento.getNumberOfPages(); numero++) {
                pagina.setStartPage(numero);
                pagina.setEndPage(numero);
                String texto = pagina.getText(documento);
                if (texto.contains(String.format("Condición %03d:", condiciones))) paginaUltimoAlcance = numero;
                if (texto.contains("DATOS BANCARIOS")) {
                    assertThat(paginaBancos).isEqualTo(-1);
                    paginaBancos = numero;
                    assertThat(texto).contains("INTERBANK", "BANCO DE LA NACIÓN", "Titular: INCOVEC", "SUBTOTAL NETO", "TOTAL");
                }
            }
            assertThat(paginaBancos).isEqualTo(1).isLessThanOrEqualTo(paginaUltimoAlcance);
            assertThat(completo).contains("Atentamente");
        }
        Path salida = Path.of("target", "pdf-verification");
        Files.createDirectories(salida);
        Files.write(salida.resolve("cotizacion-alcances-" + condiciones + ".pdf"), pdf);
    }

    private void comprobarPaginacion(PDDocument documento) throws Exception {
        PDFTextStripper pagina = new PDFTextStripper();
        // Los contadores se dibujan al final del flujo PDF; leer en el orden visual de la página.
        pagina.setSortByPosition(true);
        for (int numero = 1; numero <= documento.getNumberOfPages(); numero++) {
            pagina.setStartPage(numero);
            pagina.setEndPage(numero);
            assertThat(pagina.getText(documento))
                    .contains("Página " + numero + " de " + documento.getNumberOfPages(), "www.incovec.com");
        }
    }

    @Test
    void alcanceSinSaltosManualesTambienPuedeOcuparVariasPaginas() throws Exception {
        cotizacion.setAlcanceServicio("INICIOALCANCE "
                + "El servicio incluye inspección, coordinación de acceso, verificación de seguridad y entrega del informe técnico. ".repeat(200)
                + "FINALALCANCE");
        cotizacion.setVersion(cotizaciones.findById(cotizacion.getId()).orElseThrow().getVersion());
        cotizacionService.actualizarCotizacion(cotizacion.getId(), cotizacion);
        detalleService.guardarDetalle(detalle(TipoDescuento.MONTO, "30"));
        try (PDDocument documento = PDDocument.load(pdfService.generarPdf(cotizacion.getCodigo()))) {
            assertThat(documento.getNumberOfPages()).isGreaterThan(1);
            comprobarPaginacion(documento);
            assertThat(new PDFTextStripper().getText(documento)).contains("INICIOALCANCE", "FINALALCANCE", "DATOS BANCARIOS");
        }
    }

    private void comprobarLogo(PDDocument documento) throws Exception {
        boolean logoEncontrado = false;
        var recursos = documento.getPage(0).getResources();
        for (var nombre : recursos.getXObjectNames()) {
            if (recursos.getXObject(nombre) instanceof PDImageXObject imagen
                    && imagen.getWidth() == 592 && imagen.getHeight() == 599) {
                assertThat(imagen.getSoftMask()).as("El logo conserva su transparencia").isNotNull();
                logoEncontrado = true;
            }
        }
        assertThat(logoEncontrado).as("El PDF incluye el logo original de INCOVEC").isTrue();
    }

    private org.springframework.mock.web.MockMultipartFile datosAdjuntos(boolean externo, String total) {
        return datosAdjuntos(externo, total, null);
    }

    private org.springframework.mock.web.MockMultipartFile datosAdjuntos(boolean externo, String total, Long id) {
        String datos = """
                {"cotizacion":{"cliente":{"id":%d},"vigenciaDias":30,"asunto":"Propuesta anual","version":%s},
                 "pdfAdjunto":%s,"referenciaPdf":"SR_OSA_16112026","subtotal":236550,"igv":42579,"total":%s}
                """.formatted(cliente.getId(), id == null ? "null" : cotizaciones.findById(id).orElseThrow().getVersion().toString(), externo, total);
        return new org.springframework.mock.web.MockMultipartFile("datos", "", "application/json",
                datos.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private org.springframework.mock.web.MockMultipartFile archivoAdjunto(byte[] bytes) {
        return new org.springframework.mock.web.MockMultipartFile("archivo", "propuesta-belmond.pdf", "application/pdf", bytes);
    }

    @Test
    void guardaPdfExternoYConservaElArchivoAlEmitir() throws Exception {
        detalleService.guardarDetalle(detalle(TipoDescuento.NINGUNO, "0"));
        byte[] original = pdfService.generarPdf(cotizacion.getCodigo());
        var resultado = mvc.perform(multipart("/api/cotizaciones/pdf-adjunto")
                        .file(datosAdjuntos(true, "279129")).file(archivoAdjunto(original)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pdfAdjunto").value(true))
                .andExpect(jsonPath("$.nombrePdf").value("propuesta-belmond.pdf"))
                .andExpect(jsonPath("$.referenciaPdf").value("SR_OSA_16112026"))
                .andExpect(jsonPath("$.total").value(279129))
                .andReturn().getResponse().getContentAsString();
        long id = com.jayway.jsonpath.JsonPath.<Number>read(resultado, "$.id").longValue();
        String codigo = com.jayway.jsonpath.JsonPath.read(resultado, "$.codigo");
        assertThat(pdfService.generarPdf(codigo)).isEqualTo(original);
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, "/api/cotizaciones/{id}/pdf-adjunto", id)
                        .file(datosAdjuntos(true, "279129", id)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombrePdf").value("propuesta-belmond.pdf"));
        var entrada = detalle(TipoDescuento.NINGUNO, "0");
        entrada.setCotizacion(cotizaciones.findById(id).orElseThrow());
        assertThatThrownBy(() -> detalleService.guardarDetalle(entrada)).isInstanceOf(IllegalArgumentException.class);
        cotizacionService.actualizarEstadoCotizacion(id, EstadoCotizacion.ENVIADA);
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, "/api/cotizaciones/{id}/pdf-adjunto", id)
                        .file(datosAdjuntos(true, "279129", id)).file(archivoAdjunto(original)))
                .andExpect(status().isBadRequest());
        cliente.setDireccion("Dirección actualizada");
        clientes.save(cliente);
        cotizacionService.actualizarEstadoCotizacion(id, EstadoCotizacion.ACEPTADA);
        assertThat(pdfService.generarPdf(codigo)).isEqualTo(original);
        mvc.perform(get("/api/cotizaciones/{codigo}/pdf", codigo).param("vistaPrevia", "true"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "inline; filename=\"" + codigo + ".pdf\""))
                .andExpect(content().bytes(original));
    }

    @Test
    void validaArchivoYMontosYPermiteBorradorSinPdf() throws Exception {
        long cantidad = cotizaciones.count();
        mvc.perform(multipart("/api/cotizaciones/pdf-adjunto")
                        .file(datosAdjuntos(true, "279129")).file(archivoAdjunto("archivo falso".getBytes())))
                .andExpect(status().isBadRequest());
        assertThat(cotizaciones.count()).isEqualTo(cantidad);
        mvc.perform(multipart("/api/cotizaciones/pdf-adjunto").file(datosAdjuntos(true, "278629")))
                .andExpect(status().isBadRequest());
        assertThat(cotizaciones.count()).isEqualTo(cantidad);
        String borrador = mvc.perform(multipart("/api/cotizaciones/pdf-adjunto").file(datosAdjuntos(true, "279129")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.nombrePdf").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        long id = com.jayway.jsonpath.JsonPath.<Number>read(borrador, "$.id").longValue();
        assertThatThrownBy(() -> cotizacionService.actualizarEstadoCotizacion(id, EstadoCotizacion.ENVIADA))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Adjunta el PDF");
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, "/api/cotizaciones/{id}/pdf-adjunto", id)
                        .file(datosAdjuntos(false, "279129", id)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pdfAdjunto").value(false))
                .andExpect(jsonPath("$.total").value(0));
        cotizacionService.eliminarCotizacion(id);
    }

    @Test
    void reemplazaPdfSoloEnBorradorYNoMezclaPartidasConAdjuntos() throws Exception {
        detalleService.guardarDetalle(detalle(TipoDescuento.NINGUNO, "0"));
        byte[] original = pdfService.generarPdf(cotizacion.getCodigo());
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, "/api/cotizaciones/{id}/pdf-adjunto", cotizacion.getId())
                        .file(datosAdjuntos(true, "279129", cotizacion.getId())).file(archivoAdjunto(original)))
                .andExpect(status().isBadRequest());
        var creada = mvc.perform(multipart("/api/cotizaciones/pdf-adjunto")
                        .file(datosAdjuntos(true, "279129")).file(archivoAdjunto(original)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = com.jayway.jsonpath.JsonPath.<Number>read(creada, "$.id").longValue();
        String codigo = com.jayway.jsonpath.JsonPath.read(creada, "$.codigo");
        cotizacion.setAlcanceServicio("Documento actualizado para comprobar el reemplazo");
        cotizacion.setVersion(cotizaciones.findById(cotizacion.getId()).orElseThrow().getVersion());
        cotizacionService.actualizarCotizacion(cotizacion.getId(), cotizacion);
        byte[] reemplazo = pdfService.generarPdf(cotizacion.getCodigo());
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, "/api/cotizaciones/{id}/pdf-adjunto", id)
                        .file(datosAdjuntos(true, "279129", id)).file(archivoAdjunto(reemplazo)))
                .andExpect(status().isOk());
        assertThat(pdfService.generarPdf(codigo)).isEqualTo(reemplazo).isNotEqualTo(original);
        cotizacionService.eliminarCotizacion(id);
    }


    @Test
    void conservaFormatoDeAlcancesEnElPdfYLimpiaContenidoAjeno() throws Exception {
        String marcado = """
                <div data-texto-enriquecido="true"><p><strong>NEGRITA</strong> <em>CURSIVA</em> <u>SUBRAYADO</u></p>
                <p><span style="color: rgb(180, 35, 24);font-size:99px;background:url(https://example.invalid)">ROJO</span></p>
                <ul><li>Limpieza de campanas</li><li>Limpieza de filtros</li></ul>
                <ol><li>Coordinar ingreso</li><li>Entregar certificado</li></ol>
                <script>alert(1)</script><img src="https://example.invalid" onerror="alert(1)">
                <p onclick="alert(1)">Texto final &amp; condiciones</p></div>
                """;
        cotizacion.setAlcanceServicio(marcado);
        cotizacion.setVersion(cotizaciones.findById(cotizacion.getId()).orElseThrow().getVersion());
        var actualizada = cotizacionService.actualizarCotizacion(cotizacion.getId(), cotizacion);
        assertThat(actualizada.getAlcanceServicio()).contains("<strong>NEGRITA</strong>", "color: #b42318", "<ul>", "<ol>")
                .doesNotContain("<script", "onclick", "<img", "99px", "example.invalid");
        detalleService.guardarDetalle(detalle(TipoDescuento.NINGUNO, "0"));
        byte[] pdf = pdfService.generarPdf(cotizacion.getCodigo());
        try (PDDocument documento = PDDocument.load(pdf)) {
            assertThat(new PDFTextStripper().getText(documento))
                    .contains("NEGRITA", "CURSIVA", "SUBRAYADO", "ROJO", "Limpieza de campanas", "Entregar certificado",
                            "Texto final & condiciones").doesNotContain("<strong>", "<span>");
            var lector = new PDFTextStripper() {
                { addOperator(new org.apache.pdfbox.contentstream.operator.color.SetNonStrokingDeviceRGBColor()); }
                boolean negrita;
                boolean rojo;
                @Override
                protected void processTextPosition(org.apache.pdfbox.text.TextPosition texto) {
                    if (texto.getUnicode().equals("N") && texto.getFont().getName().contains("Bold")) negrita = true;
                    try {
                        if (texto.getUnicode().equals("R") && getGraphicsState().getNonStrokingColor().toRGB() == 0xb42318) rojo = true;
                    } catch (java.io.IOException ex) {
                        throw new IllegalStateException(ex);
                    }
                    super.processTextPosition(texto);
                }
            };
            lector.getText(documento);
            assertThat(lector.negrita).isTrue();
            assertThat(lector.rojo).isTrue();
            assertThat(documento.getNumberOfPages()).isEqualTo(1);
        }
        Path salida = Path.of("target", "pdf-verification", "cotizacion-alcances-formato.pdf");
        Files.createDirectories(salida.getParent());
        Files.write(salida, pdf);
    }

    @Test
    void lasPlantillasConservanFormatoYRechazanTextoVacio() {
        var plantilla = new PlantillaAlcance("Alcances con formato",
                "<div data-texto-enriquecido=\"true\"><p><strong>Incluye inspección</strong></p><ul><li>Certificado</li></ul></div>",
                java.util.Set.of(), java.util.Set.of());
        assertThat(plantilla.getTexto()).contains("<strong>", "<ul>");
        assertThatThrownBy(() -> new PlantillaAlcance("Vacía",
                "<div data-texto-enriquecido=\"true\"><p><br></p></div>", java.util.Set.of(), java.util.Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }


    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void conservaLineasEnBlancoDeLosAlcancesEnElPdf(boolean conFormato) throws Exception {
        String alcance = conFormato
                ? "<div data-texto-enriquecido=\"true\"><p>LINEAUNO</p><p></p><p><strong></strong></p><p>LINEADOS</p><p>LINEATRES</p></div>"
                : "LINEAUNO\n\n\nLINEADOS\nLINEATRES";
        cotizacion.setAlcanceServicio(alcance);
        cotizacion.setVersion(cotizaciones.findById(cotizacion.getId()).orElseThrow().getVersion());
        cotizacionService.actualizarCotizacion(cotizacion.getId(), cotizacion);
        detalleService.guardarDetalle(detalle(TipoDescuento.NINGUNO, "0"));
        byte[] pdf = pdfService.generarPdf(cotizacion.getCodigo());
        try (PDDocument documento = PDDocument.load(pdf)) {
            var posiciones = new java.util.HashMap<String, Float>();
            var lector = new PDFTextStripper() {
                @Override
                protected void writeString(String texto, List<org.apache.pdfbox.text.TextPosition> caracteres) {
                    for (String linea : List.of("LINEAUNO", "LINEADOS", "LINEATRES")) {
                        if (texto.contains(linea)) posiciones.put(linea, caracteres.get(0).getYDirAdj());
                    }
                }
            };
            lector.getText(documento);
            assertThat(posiciones).containsKeys("LINEAUNO", "LINEADOS", "LINEATRES");
            float saltoNormal = posiciones.get("LINEATRES") - posiciones.get("LINEADOS");
            float saltoConBlancos = posiciones.get("LINEADOS") - posiciones.get("LINEAUNO");
            assertThat(saltoConBlancos).isGreaterThan(saltoNormal * 2.8f);
        }
        Path salida = Path.of("target", "pdf-verification", conFormato ? "alcances-espacios-formato.pdf" : "alcances-espacios-texto.pdf");
        Files.createDirectories(salida.getParent());
        Files.write(salida, pdf);
    }

}

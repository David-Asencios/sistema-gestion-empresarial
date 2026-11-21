package com.gestioncomercial.backend;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;
import java.util.Map;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Cada petición confirma su propia transacción para verificar también el rollback. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:auditoria_validaciones;MODE=MySQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ValidacionesAuditoriaIntegrationTests {
    @Autowired MockMvc mvc;
    private final JsonMapper json = JsonMapper.builder().build();

    @ParameterizedTest
    @ValueSource(strings = {"ABC", "1234567890", "123456789012", "2012345678A", "２０１２３４５６７８９"})
    void rechazaRucInvalidoAlCrearYActualizar(String ruc) throws Exception {
        var datos = Map.of("razonSocial", "Cliente", "nombreContacto", "Contacto", "ruc", ruc);
        mvc.perform(post("/api/clientes").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(datos)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.ruc").exists());
        long cliente = cliente();
        mvc.perform(put("/api/clientes/{id}", cliente).with(VersionesSolicitud.actual(mvc)).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(datos))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/clientes/{id}", cliente)).andExpect(jsonPath("$.ruc").doesNotExist());
    }

    @Test
    void normalizaRucConEspaciosYPreservaAusencia() throws Exception {
        long id = crear("/api/clientes", Map.of("razonSocial", "Cliente RUC", "nombreContacto", "Contacto",
                "ruc", " 20987654321 "));
        mvc.perform(get("/api/clientes/{id}", id)).andExpect(jsonPath("$.ruc").value("20987654321"));
        actualizar("/api/clientes/" + id, Map.of("razonSocial", "Cliente RUC", "nombreContacto", "Contacto", "ruc", "   "), 200);
        mvc.perform(get("/api/clientes/{id}", id)).andExpect(jsonPath("$.ruc").doesNotExist());
        cliente();
        cliente();
    }

    @ParameterizedTest
    @ValueSource(strings = {"servicios", "productos"})
    void catalogoLimitaBytesUtf8YNoReemplazaDescripcionSiFalla(String catalogo) throws Exception {
        String limite = "á".repeat(30000);
        long id = crear("/api/" + catalogo, Map.of("nombre", "Descripción límite", "descripcion", limite, "precioReferencial", 10));
        actualizar("/api/" + catalogo + "/" + id,
                Map.of("nombre", "Cambio inválido", "descripcion", limite + "á", "precioReferencial", 10), 400);
        mvc.perform(get("/api/" + catalogo + "/{id}", id)).andExpect(jsonPath("$.descripcion").value(limite))
                .andExpect(jsonPath("$.nombre").value("Descripción límite"));
        mvc.perform(post("/api/" + catalogo).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("nombre", "Inválido", "descripcion", "x".repeat(60001),
                        "precioReferencial", 10)))).andExpect(status().isBadRequest());
    }

    @Test
    void alcancesRespetanBytesCaracteresYLineasEnBlanco() throws Exception {
        long cliente = cliente();
        String limite = "á".repeat(30000);
        long id = crear("/api/cotizaciones", Map.of("cliente", Map.of("id", cliente), "alcanceServicio", limite));
        actualizar("/api/cotizaciones/" + id, Map.of("cliente", Map.of("id", cliente),
                "alcanceServicio", limite + "á"), 400);
        mvc.perform(get("/api/cotizaciones/{id}", id)).andExpect(jsonPath("$.alcanceServicio").value(limite));
        actualizar("/api/cotizaciones/" + id, Map.of("cliente", Map.of("id", cliente),
                "alcanceServicio", "x".repeat(50001)), 400);
        String texto = "\nPrimera\n\nÚltima\n";
        actualizar("/api/cotizaciones/" + id, Map.of("cliente", Map.of("id", cliente), "alcanceServicio", texto), 200);
        mvc.perform(get("/api/cotizaciones/{id}", id)).andExpect(jsonPath("$.alcanceServicio").value(texto));
        actualizar("/api/cotizaciones/" + id, Map.of("cliente", Map.of("id", cliente),
                "alcanceServicio", "x".repeat(50000)), 200);
    }

    @ParameterizedTest
    @ValueSource(strings = {"servicios", "productos"})
    void impideNuevaAsignacionInactivaPeroConservaLaOriginal(String catalogo) throws Exception {
        String concepto = catalogo.equals("servicios") ? "servicio" : "producto";
        long id = crear("/api/" + catalogo, Map.of("nombre", "Concepto", "precioReferencial", 10));
        long cotizacion = cotizacion();
        long linea = crear("/api/detalles-cotizacion", linea(cotizacion, concepto, id));
        actualizar("/api/" + catalogo + "/" + id, Map.of("nombre", "Concepto retirado", "precioReferencial", 10, "activo", false), 200);
        mvc.perform(post("/api/detalles-cotizacion").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(linea(cotizacion, concepto, id)))).andExpect(status().isBadRequest());
        actualizar("/api/detalles-cotizacion/" + linea, linea(cotizacion, concepto, id), 200);
        long otro = crear("/api/" + catalogo, Map.of("nombre", "Otro retirado", "precioReferencial", 10, "activo", false));
        actualizar("/api/detalles-cotizacion/" + linea, linea(cotizacion, concepto, otro), 400);
        actualizar("/api/detalles-cotizacion/" + linea, linea(cotizacion(), concepto, id), 400);
        mvc.perform(get("/api/detalles-cotizacion/{id}", linea))
                .andExpect(jsonPath("$." + concepto + ".id").value(id))
                .andExpect(jsonPath("$.cotizacion.id").value(cotizacion))
                .andExpect(jsonPath("$.subtotal").value(10));
    }

    @ParameterizedTest
    @ValueSource(strings = {"servicios", "productos"})
    void plantillaRechazaIdsInexistentesAlCrearYActualizar(String catalogo) throws Exception {
        var invalida = Map.of("nombre", "Inválida", "texto", "No guardar",
                "servicios", catalogo.equals("servicios") ? List.of(999999999) : List.of(),
                "productos", catalogo.equals("productos") ? List.of(999999999) : List.of());
        mvc.perform(post("/api/plantillas-alcance").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(invalida))).andExpect(status().isBadRequest());
        long id = crear("/api/plantillas-alcance",
                Map.of("nombre", "Original", "texto", "Conservar", "servicios", List.of(), "productos", List.of()));
        actualizar("/api/plantillas-alcance/" + id, invalida, 400);
        var respuesta = mvc.perform(get("/api/plantillas-alcance")).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(respuesta, "$[?(@.id == " + id + ")].texto")).containsExactly("Conservar");
    }

    @ParameterizedTest
    @ValueSource(strings = {"servicios", "productos"})
    void protegeCatalogoAsociadoHastaDesvincularPlantilla(String catalogo) throws Exception {
        long id = crear("/api/" + catalogo, Map.of("nombre", "Asociado", "precioReferencial", 10));
        long plantilla = crear("/api/plantillas-alcance", Map.of("nombre", "Plantilla", "texto", "Alcances",
                "servicios", catalogo.equals("servicios") ? List.of(id) : List.of(),
                "productos", catalogo.equals("productos") ? List.of(id) : List.of()));
        mvc.perform(delete("/api/" + catalogo + "/{id}", id)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("plantilla")));
        actualizar("/api/" + catalogo + "/" + id, Map.of("nombre", "Asociado", "precioReferencial", 10, "activo", false), 200);
        actualizar("/api/plantillas-alcance/" + plantilla,
                Map.of("nombre", "Plantilla", "texto", "Alcances", "servicios", List.of(), "productos", List.of()), 200);
        mvc.perform(delete("/api/" + catalogo + "/{id}", id)).andExpect(status().isNoContent());
    }

    @Test
    void plantillaMantieneLimiteVisibleConTextoPlanoYFormato() throws Exception {
        for (String texto : List.of("a".repeat(4001), "<div data-texto-enriquecido=\"true\"><p>" + "a".repeat(4001) + "</p></div>")) {
            mvc.perform(post("/api/plantillas-alcance").contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("nombre", "Extensa", "texto", texto, "servicios", List.of(), "productos", List.of()))))
                    .andExpect(status().isBadRequest());
        }
        crear("/api/plantillas-alcance", Map.of("nombre", "Límite", "texto", "a".repeat(4000), "servicios", List.of(), "productos", List.of()));
    }

    private long cliente() throws Exception {
        return crear("/api/clientes", Map.of("razonSocial", "Cliente de pruebas", "nombreContacto", "Contacto"));
    }
    private long cotizacion() throws Exception {
        return crear("/api/cotizaciones", Map.of("cliente", Map.of("id", cliente())));
    }
    private Map<String, Object> linea(long cotizacion, String concepto, long id) {
        return Map.of("cotizacion", Map.of("id", cotizacion), concepto, Map.of("id", id),
                "descripcion", "Descripción conservada", "cantidad", 1, "precioUnitario", 10);
    }
    private long crear(String ruta, Object cuerpo) throws Exception {
        String resultado = mvc.perform(post(ruta).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.<Number>read(resultado, "$.id").longValue();
    }
    private void actualizar(String ruta, Object cuerpo, int estado) throws Exception {
        mvc.perform(put(ruta).with(VersionesSolicitud.actual(mvc)).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo)))
                .andExpect(status().is(estado));
    }
}

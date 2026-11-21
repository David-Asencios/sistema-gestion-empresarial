package com.gestioncomercial.backend;

import com.gestioncomercial.backend.entity.Cliente;
import com.gestioncomercial.backend.repository.ClienteRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Sin transacción de prueba: verifica también el mapeo con open-in-view desactivado. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:clientes_dto_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ClientesDtoIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired ClienteRepository clientes;
    private Cliente existente;

    @BeforeEach
    void preparar() {
        clientes.deleteAll();
        existente = new Cliente();
        existente.setRazonSocial("Cliente original");
        existente.setNombreContacto("Contacto original");
        existente = clientes.save(existente);
    }

    @Test
    void crearClienteIgnoraIdAjenoYActualizarUsaIdDeRuta() throws Exception {
        String cuerpo = """
                {"id":%d,"razonSocial":"Cliente nuevo","nombreContacto":"Contacto",
                 "activo":false,"telefono":"999999999","correo":"contacto@example.com","direccion":"Lima"}
                """.formatted(existente.getId());
        String respuesta = mvc.perform(post("/api/clientes").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.activo").value(false))
                .andReturn().getResponse().getContentAsString();
        long nuevoId = ((Number) JsonPath.read(respuesta, "$.id")).longValue();
        assertThat(nuevoId).isNotEqualTo(existente.getId());
        assertThat(clientes.findById(existente.getId()).orElseThrow().getRazonSocial()).isEqualTo("Cliente original");
        mvc.perform(put("/api/clientes/{id}", nuevoId).with(VersionesSolicitud.actual(mvc)).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo.replace("Cliente nuevo", "Cliente actualizado")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(nuevoId))
                .andExpect(jsonPath("$.razonSocial").value("Cliente actualizado"));
        mvc.perform(get("/api/clientes/{id}", nuevoId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.correo").value("contacto@example.com"))
                .andExpect(jsonPath("$.telefono").value("999999999")).andExpect(jsonPath("$.direccion").value("Lima"));
        mvc.perform(get("/api/clientes")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\"razonSocial\":\"\"", "\"nombreContacto\":\" \"", "\"correo\":\"incorrecto\"",
            "\"telefono\":\"1234567890\"", "\"ruc\":\"123456789012\"", "\"activo\":null"
    })
    void clienteInvalidoDevuelveErroresPorCampoYNoPersiste(String campo) throws Exception {
        String cuerpo = "{\"razonSocial\":\"Válido\",\"nombreContacto\":\"Contacto\"," + campo + "}";
        // Sustituir el campo, evitando claves JSON duplicadas.
        if (campo.startsWith("\"razonSocial\"")) cuerpo = "{\"nombreContacto\":\"Contacto\"," + campo + "}";
        if (campo.startsWith("\"nombreContacto\"")) cuerpo = "{\"razonSocial\":\"Válido\"," + campo + "}";
        String nombre = campo.substring(1, campo.indexOf('"', 1));
        mvc.perform(post("/api/clientes").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$." + nombre).exists());
        mvc.perform(put("/api/clientes/{id}", existente.getId()).with(VersionesSolicitud.actual(mvc)).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest());
        assertThat(clientes.count()).isEqualTo(1);
        assertThat(clientes.findById(existente.getId()).orElseThrow().getRazonSocial()).isEqualTo("Cliente original");
    }

    @Test
    void permiteEliminarClienteSinRelaciones() throws Exception {
        mvc.perform(delete("/api/clientes/{id}", existente.getId())).andExpect(status().isNoContent());
        mvc.perform(get("/api/clientes/{id}", existente.getId())).andExpect(status().isNotFound());
    }
}

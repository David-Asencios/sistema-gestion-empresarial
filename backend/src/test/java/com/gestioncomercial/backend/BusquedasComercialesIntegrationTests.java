package com.gestioncomercial.backend;

import com.gestioncomercial.backend.entity.*;
import com.gestioncomercial.backend.repository.ClienteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.stream.Stream;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:busquedas_comerciales_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class BusquedasComercialesIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired ClienteRepository clientes;
    private Cliente beta;

    @BeforeEach
    void preparar() {
        clientes.deleteAll();
        cliente("Alfa equipos", "20111111111", "Lucia", true);
        beta = cliente("Beta", "20222222222", "ALFA contacto", false);
        cliente("Gamma 100%_!", null, "Marco", true);
        cliente("Delta", "20333333333", "Pedro", true);
    }

    private Cliente cliente(String nombre, String ruc, String contacto, boolean activo) {
        Cliente cliente = new Cliente();
        cliente.setRazonSocial(nombre);
        cliente.setRuc(ruc);
        cliente.setNombreContacto(contacto);
        cliente.setActivo(activo);
        return clientes.save(cliente);
    }

    @Test
    void activoInvalidoDevuelve400() throws Exception {
        mvc.perform(get("/api/clientes/buscar").param("activo", "invalido"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").exists());
    }
}

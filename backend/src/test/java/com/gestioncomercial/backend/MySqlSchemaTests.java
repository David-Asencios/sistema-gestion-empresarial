package com.gestioncomercial.backend;

import com.gestioncomercial.backend.dto.CotizacionMapper;
import com.gestioncomercial.backend.repository.CotizacionRepository;
import com.gestioncomercial.backend.repository.DetalleCotizacionRepository;
import com.gestioncomercial.backend.repository.SecuenciaCotizacionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.session.SessionRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import javax.sql.DataSource;
import static org.assertj.core.api.Assertions.assertThat;

/** Requiere credenciales SELECT independientes; no inicializa usuarios, datos ni sesiones. */
@SpringBootTest
@ActiveProfiles("mysql-verify")
@EnabledIfEnvironmentVariable(named = "MYSQL_VERIFY", matches = "true")
@Transactional(readOnly = true)
class MySqlSchemaTests {
    @Autowired CotizacionRepository cotizaciones;
    @Autowired DetalleCotizacionRepository detalles;
    @Autowired SecuenciaCotizacionRepository secuencia;
    @Autowired ApplicationContext contexto;
    @Autowired DataSource dataSource;
    @Autowired JdbcTemplate jdbc;

    @Test
    void excluyeInicializadoresYUsaCredencialesDeLectura() throws Exception {
        assertThat(contexto.containsBean("inicioAplicacion")).isFalse();
        assertThat(contexto.getBeansOfType(SessionRepository.class)).isEmpty();
        try (var conexion = dataSource.getConnection()) {
            assertThat(conexion.isReadOnly()).isTrue();
        }
        var permisos = jdbc.queryForList("SHOW GRANTS", String.class);
        assertThat(permisos).isNotEmpty().allSatisfy(permiso -> {
            String grant = permiso.toUpperCase(java.util.Locale.ROOT);
            assertThat(grant.startsWith("GRANT SELECT ON ") || grant.startsWith("GRANT USAGE ON "))
                    .as("La verificación requiere una cuenta dedicada con permisos únicamente SELECT").isTrue();
            assertThat(grant).doesNotContain("WITH GRANT OPTION");
        });
    }

    @Test
    void validaEsquemaYLecturaDeDtos() {
        cotizaciones.listarConCliente().forEach(CotizacionMapper::toResponse);
        detalles.listarConRelaciones().forEach(CotizacionMapper::toResponse);
        long mayorNumero = cotizaciones.listarConCliente().stream()
                .map(c -> c.getCodigo()).filter(c -> c.matches("COT-[0-9]+"))
                .mapToLong(c -> Long.parseLong(c.substring(4))).max().orElse(0);
        assertThat(secuencia.findById(1L).orElseThrow().getUltimoNumero()).isGreaterThanOrEqualTo(mayorNumero);
    }
}

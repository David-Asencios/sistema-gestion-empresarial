package com.gestioncomercial.backend.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;

@Component
@Profile("!mysql-verify")
@ConditionalOnProperty(name = "app.auth.enabled", havingValue = "true", matchIfMissing = true)
class InicioAplicacion implements ApplicationRunner {
    private final CuentaService cuentas;
    private final JdbcTemplate jdbc;
    private final String usuario;
    private final String clave;

    InicioAplicacion(CuentaService cuentas, JdbcTemplate jdbc,
            @Value("${APP_ADMIN_USERNAME:admin}") String usuario,
            @Value("${APP_ADMIN_PASSWORD:}") String clave) {
        this.cuentas = cuentas;
        this.jdbc = jdbc;
        this.usuario = usuario;
        this.clave = clave;
    }

    @Override
    public void run(org.springframework.boot.ApplicationArguments args) {
        jdbc.update("INSERT INTO secuencia_cotizacion (id, ultimo_numero) "
                + "SELECT 1, 0 WHERE NOT EXISTS (SELECT 1 FROM secuencia_cotizacion WHERE id = 1)");
        if (cuentas.cantidad() == 0) {
            if (clave.isBlank()) throw new IllegalStateException("Define APP_ADMIN_PASSWORD para el primer administrador");
            cuentas.crear(usuario, "Administrador", Rol.ADMINISTRADOR, clave);
        }
    }
}

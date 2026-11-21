package com.gestioncomercial.backend.auth;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class EquipoComercial {
    public record Integrante(Long id, String nombre) {}

    private final CuentaRepository cuentas;

    EquipoComercial(CuentaRepository cuentas) {
        this.cuentas = cuentas;
    }

    public List<Integrante> disponibles() {
        return cuentas.findAllByOrderByUsernameAsc().stream().filter(cuenta -> cuenta.activo)
                .map(EquipoComercial::integrante).toList();
    }

    public Optional<Integrante> activo(Long id) {
        return cuentas.findById(id).filter(cuenta -> cuenta.activo).map(EquipoComercial::integrante);
    }

    public Optional<Integrante> actual() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof CuentaService.Identidad identidad)) {
            return Optional.empty();
        }
        return activo(identidad.id());
    }

    private static Integrante integrante(Cuenta cuenta) {
        return new Integrante(cuenta.id, cuenta.nombreCompleto);
    }
}

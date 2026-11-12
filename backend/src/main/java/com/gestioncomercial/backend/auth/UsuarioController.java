package com.gestioncomercial.backend.auth;

import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/usuarios")
class UsuarioController {
    record Alta(String username, String nombreCompleto, Rol rol, String claveTemporal) {}
    record Edicion(String nombreCompleto, Rol rol, Boolean activo) {}
    record Restablecer(String claveTemporal) {}

    private final CuentaService cuentas;

    UsuarioController(CuentaService cuentas) {
        this.cuentas = cuentas;
    }

    @GetMapping
    List<CuentaService.Perfil> listar() {
        return cuentas.listar();
    }

    @PostMapping
    ResponseEntity<CuentaService.Perfil> crear(@RequestBody Alta datos) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cuentas.crear(
                datos.username(), datos.nombreCompleto(), datos.rol(), datos.claveTemporal()));
    }

    @PutMapping("/{id}")
    CuentaService.Perfil editar(@AuthenticationPrincipal CuentaService.Identidad actor,
            @PathVariable Long id, @RequestBody Edicion datos) {
        return cuentas.editar(actor.id(), id, datos.nombreCompleto(), datos.rol(), datos.activo());
    }

    @PostMapping("/{id}/restablecer-clave")
    ResponseEntity<Void> restablecer(@AuthenticationPrincipal CuentaService.Identidad actor,
            @PathVariable Long id, @RequestBody Restablecer datos) {
        cuentas.restablecer(actor.id(), id, datos.claveTemporal());
        return ResponseEntity.noContent().build();
    }
}

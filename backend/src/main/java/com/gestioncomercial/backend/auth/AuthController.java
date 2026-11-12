package com.gestioncomercial.backend.auth;

import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
class AuthController {
    record Credenciales(String username, String password) {}
    record Cambio(String passwordActual, String passwordNueva) {}
    record Sesion(long inactividadSegundos, Instant expiraPorInactividadEn, Instant expiraAbsolutamenteEn) {}
    record Acceso(CuentaService.Perfil usuario, Sesion sesion) {}

    private final CuentaService cuentas;
    private final SecurityContextRepository contextos;
    private final CookieCsrfTokenRepository csrf;
    private final IntentosLogin intentos;
    private final long horas;

    AuthController(CuentaService cuentas, SecurityContextRepository contextos,
                   CookieCsrfTokenRepository csrf, IntentosLogin intentos,
                   @Value("${app.auth.max-hours:8}") long horas) {
        this.cuentas = cuentas;
        this.contextos = contextos;
        this.csrf = csrf;
        this.intentos = intentos;
        this.horas = horas;
    }

    @GetMapping("/csrf")
    Map<String, String> token(CsrfToken token) {
        token.getToken();
        return Map.of("headerName", token.getHeaderName());
    }

    @PostMapping("/login")
    ResponseEntity<?> login(@RequestBody Credenciales datos, HttpServletRequest req, HttpServletResponse res) {
        String usuario = CuentaService.normalizar(datos.username());
        if (usuario.isEmpty() || usuario.length() > 50 || datos.password() == null
                || datos.password().isEmpty() || datos.password().length() > 128) {
            return respuesta(400, "REQUEST_INVALIDO", "Indica un usuario y una contraseña válidos");
        }
        int espera = intentos.admitir(req.getRemoteAddr(), usuario);
        if (espera > 0) return ResponseEntity.status(429).header("Retry-After", Integer.toString(espera))
                .body(Map.of("codigo", "DEMASIADOS_INTENTOS", "mensaje", "Espera antes de volver a intentar"));
        var login = cuentas.autenticar(usuario, datos.password());
        if (login == null) {
            intentos.fallo(usuario);
            return respuesta(401, "CREDENCIALES_INVALIDAS", "Usuario o contraseña incorrectos");
        }
        intentos.exito(usuario);
        cerrar(req, res);
        var sesion = req.getSession(true);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(Seguridad.autenticacion(login.identidad(), login.perfil()));
        SecurityContextHolder.setContext(context);
        contextos.saveContext(context, req, res);
        return ResponseEntity.ok(acceso(login.perfil(), login.identidad(), sesion));
    }

    @GetMapping("/me")
    Acceso me(@AuthenticationPrincipal CuentaService.Identidad id, HttpServletRequest req) {
        return acceso((CuentaService.Perfil) req.getAttribute(Seguridad.PERFIL), id, req.getSession(false));
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(HttpServletRequest req, HttpServletResponse res) {
        cerrar(req, res);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout-todas")
    ResponseEntity<Void> todas(@AuthenticationPrincipal CuentaService.Identidad id,
                               HttpServletRequest req, HttpServletResponse res) {
        cuentas.revocar(id);
        return logout(req, res);
    }

    @PostMapping("/cambiar-clave")
    ResponseEntity<Void> cambiar(@AuthenticationPrincipal CuentaService.Identidad id,
            @RequestBody Cambio datos, HttpServletRequest req, HttpServletResponse res) {
        cuentas.cambiar(id, datos.passwordActual(), datos.passwordNueva());
        return logout(req, res);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> sesionExpirada(ResponseStatusException ex) {
        return respuesta(ex.getStatusCode().value(), "SESION_NO_VALIDA", Seguridad.SESION_INVALIDA);
    }

    private Acceso acceso(CuentaService.Perfil perfil, CuentaService.Identidad id, HttpSession sesion) {
        long inactividad = sesion.getMaxInactiveInterval();
        Instant absoluta = id.inicio().plus(horas, ChronoUnit.HOURS);
        Instant inactiva = Instant.ofEpochMilli(sesion.getLastAccessedTime()).plusSeconds(inactividad);
        return new Acceso(perfil, new Sesion(inactividad, inactiva.isBefore(absoluta) ? inactiva : absoluta, absoluta));
    }

    private void cerrar(HttpServletRequest req, HttpServletResponse res) {
        var sesion = req.getSession(false);
        if (sesion != null) sesion.invalidate();
        SecurityContextHolder.clearContext();
        csrf.saveToken(null, req, res);
    }

    private static ResponseEntity<Map<String, String>> respuesta(int estado, String codigo, String mensaje) {
        return ResponseEntity.status(estado).body(Map.of("codigo", codigo, "mensaje", mensaje));
    }
}

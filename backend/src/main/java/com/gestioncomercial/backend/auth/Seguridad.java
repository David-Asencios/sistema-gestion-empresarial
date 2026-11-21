package com.gestioncomercial.backend.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.core.env.Environment;
import org.springframework.security.web.context.*;
import org.springframework.security.web.csrf.*;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Configuration
class Seguridad {
    static final String SESION_INVALIDA = "La sesión venció o ya no es válida";
    static final String PERFIL = Seguridad.class.getName() + ".perfil";

    @Bean PasswordEncoder passwordEncoder() {
        return Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean SecurityContextRepository contextos() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean CookieCsrfTokenRepository csrfTokens(@Value("${app.cookie-secure:false}") boolean secure) {
        var repo = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repo.setCookieCustomizer(cookie -> cookie.secure(secure).sameSite("Lax").path("/"));
        return repo;
    }

    @Bean
    SecurityFilterChain filtros(HttpSecurity http, SecurityContextRepository contextos,
            CookieCsrfTokenRepository csrfTokens, CuentaService cuentas,
            @Value("${app.auth.max-hours:8}") long horas,
            @Value("${app.auth.enabled:true}") boolean activa, Environment entorno) throws Exception {
        http.formLogin(AbstractHttpConfigurer::disable).httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable).requestCache(AbstractHttpConfigurer::disable);
        if (!activa && entorno.matchesProfiles("test")) {
            return http.csrf(AbstractHttpConfigurer::disable)
                    .authorizeHttpRequests(reglas -> reglas.anyRequest().permitAll()).build();
        }
        // Angular envía el valor de la cookie en el encabezado X-XSRF-TOKEN.
        // La API no refleja el token dentro de una respuesta comprimida.
        http.csrf(csrf -> csrf.csrfTokenRepository(csrfTokens)
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
                .securityContext(ctx -> ctx.securityContextRepository(contextos))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) -> error(res, 401, "SESION_NO_VALIDA", SESION_INVALIDA))
                        .accessDeniedHandler((req, res, ex) -> {
                            boolean csrf = ex instanceof CsrfException;
                            boolean login = "/api/auth/login".equals(req.getServletPath());
                            if (csrf && !login && req.getAttribute(PERFIL) == null) {
                                error(res, 401, "SESION_NO_VALIDA", SESION_INVALIDA);
                            } else {
                                error(res, 403, csrf ? "CSRF_INVALIDO" : "ACCESO_DENEGADO",
                                        csrf ? "Actualiza la página para renovar el token de seguridad" : "No tienes permiso para esta operación");
                            }
                        }))
                .addFilterBefore(new SesionVigente(cuentas, horas), CsrfFilter.class)
                .authorizeHttpRequests(reglas -> reglas
                        .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/api/usuarios", "/api/usuarios/**").hasRole("ADMINISTRADOR")
                        .requestMatchers(HttpMethod.DELETE, "/api/clientes/**").hasRole("ADMINISTRADOR")
                        .requestMatchers(HttpMethod.GET, "/api/servicios/**", "/api/productos/**").hasAnyRole("ADMINISTRADOR", "COMERCIAL")
                        .requestMatchers("/api/servicios/**", "/api/productos/**").hasRole("ADMINISTRADOR")
                        .requestMatchers(HttpMethod.GET, "/api/plantillas-alcance").hasAnyRole("ADMINISTRADOR", "COMERCIAL")
                        .requestMatchers("/api/plantillas-alcance", "/api/plantillas-alcance/**").hasRole("ADMINISTRADOR")
                        .requestMatchers(HttpMethod.GET, "/api/alquileres/equipos").hasAnyRole("ADMINISTRADOR", "COMERCIAL")
                        .requestMatchers("/api/alquileres/equipos", "/api/alquileres/equipos/**").hasRole("ADMINISTRADOR")
                        .requestMatchers("/api/auth/**", "/api/clientes/**",
                                "/api/cotizaciones/**", "/api/detalles-cotizacion/**",
                                "/api/alquileres", "/api/alquileres/**").hasAnyRole("ADMINISTRADOR", "COMERCIAL")
                        .anyRequest().denyAll());
        return http.build();
    }

    static UsernamePasswordAuthenticationToken autenticacion(CuentaService.Identidad identidad, CuentaService.Perfil perfil) {
        return UsernamePasswordAuthenticationToken.authenticated(identidad, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + perfil.rol().name())));
    }

    static void error(HttpServletResponse response, int estado, String codigo, String mensaje) throws IOException {
        response.setStatus(estado);
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Cache-Control", "no-store");
        // Todos los valores de este método son mensajes constantes de la aplicación.
        response.getWriter().write("{\"codigo\":\"" + codigo + "\",\"mensaje\":\"" + mensaje + "\"}");
    }

    private static final class SesionVigente extends OncePerRequestFilter {
        private final CuentaService cuentas;
        private final long horas;

        private SesionVigente(CuentaService cuentas, long horas) {
            this.cuentas = cuentas;
            this.horas = horas;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                throws ServletException, IOException {
            var context = SecurityContextHolder.getContext();
            var auth = context.getAuthentication();
            String ruta = req.getServletPath();
            boolean publica = "/api/auth/csrf".equals(ruta) || "/api/auth/login".equals(ruta) || "/error".equals(ruta);
            if (auth != null && auth.getPrincipal() instanceof CuentaService.Identidad id) {
                var perfil = Instant.now().isBefore(id.inicio().plus(horas, ChronoUnit.HOURS)) ? cuentas.validar(id) : null;
                if (perfil == null) {
                    context.setAuthentication(null);
                    var sesion = req.getSession(false);
                    if (sesion != null) sesion.invalidate();
                    if (!publica) {
                        error(res, 401, "SESION_NO_VALIDA", SESION_INVALIDA);
                        return;
                    }
                } else {
                    req.setAttribute(PERFIL, perfil);
                    if (perfil.requiereCambioClave() && !publica && !List.of("/api/auth/me", "/api/auth/logout",
                            "/api/auth/logout-todas", "/api/auth/cambiar-clave").contains(ruta)) {
                        error(res, 403, "CAMBIO_CLAVE_REQUERIDO", "Cambia tu contraseña temporal para continuar");
                        return;
                    }
                }
            }
            chain.doFilter(req, res);
        }
    }
}

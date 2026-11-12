package com.gestioncomercial.backend.auth;

import com.gestioncomercial.backend.exception.RecursoDuplicadoException;
import com.gestioncomercial.backend.exception.RecursoNoEncontradoException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.Serializable;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

@Service
class CuentaService {
    record Perfil(Long id, String username, String nombreCompleto, Rol rol,
                  boolean activo, boolean requiereCambioClave) {}
    record Identidad(Long id, String username, long version, Instant inicio) implements Serializable, java.security.Principal {
        @Override public String getName() { return username; }
    }
    record Login(Identidad identidad, Perfil perfil) {}

    private final CuentaRepository cuentas;
    private final PasswordEncoder encoder;
    private final String hashSinUsuario;

    CuentaService(CuentaRepository cuentas, PasswordEncoder encoder) {
        this.cuentas = cuentas;
        this.encoder = encoder;
        this.hashSinUsuario = encoder.encode(java.util.UUID.randomUUID().toString());
    }

    static String normalizar(String username) {
        return username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
    }

    static Perfil perfil(Cuenta c) {
        return new Perfil(c.id, c.username, c.nombreCompleto, c.rol, c.activo, c.claveTemporalExpiraEn != null);
    }

    @Transactional
    Login autenticar(String username, String password) {
        Cuenta c = cuentas.findByUsername(normalizar(username)).orElse(null);
        String hash = c == null ? hashSinUsuario : c.passwordHash;
        if (!encoder.matches(password, hash) || c == null || !c.activo
                || temporalVencida(c)) return null;
        return new Login(new Identidad(c.id, c.username, c.versionSeguridad, Instant.now()), perfil(c));
    }

    Perfil validar(Identidad identidad) {
        return cuentas.findById(identidad.id()).filter(c -> c.activo
                && c.versionSeguridad == identidad.version() && !temporalVencida(c))
                .map(CuentaService::perfil).orElse(null);
    }

    private static boolean temporalVencida(Cuenta c) {
        return c.claveTemporalExpiraEn != null && !Instant.now().isBefore(c.claveTemporalExpiraEn);
    }

    List<Perfil> listar() {
        return cuentas.findAllByOrderByUsernameAsc().stream().map(CuentaService::perfil).toList();
    }

    @Transactional
    Perfil crear(String username, String nombre, Rol rol, String clave) {
        String usuario = normalizar(username);
        if (!usuario.matches("[a-z0-9._-]{3,50}")) {
            throw new IllegalArgumentException("Usuario de 3 a 50 caracteres con letras, números, punto, guion o guion bajo");
        }
        if (cuentas.existsByUsername(usuario)) throw new RecursoDuplicadoException("El usuario ya existe");
        Cuenta c = new Cuenta();
        c.username = usuario;
        c.nombreCompleto = validarNombre(nombre);
        c.rol = rol == null ? Rol.COMERCIAL : rol;
        asignarTemporal(c, clave);
        return perfil(cuentas.save(c));
    }

    @Transactional
    Perfil editar(Long actor, Long id, String nombre, Rol rol, Boolean activo) {
        if (rol == null || activo == null) throw new IllegalArgumentException("Indica el rol y el estado");
        List<Cuenta> bloqueadas = cuentas.bloquearCuentas();
        Cuenta c = bloqueadas.stream().filter(u -> u.id.equals(id)).findFirst().orElseThrow(CuentaService::noExiste);
        if (id.equals(actor) && (!activo || rol != Rol.ADMINISTRADOR)) {
            throw new IllegalArgumentException("No puedes desactivar tu propia cuenta ni cambiar tu rol");
        }
        if (c.activo && c.rol == Rol.ADMINISTRADOR && (!activo || rol != Rol.ADMINISTRADOR)
                && bloqueadas.stream().noneMatch(u -> !u.id.equals(id) && u.activo && u.rol == Rol.ADMINISTRADOR)) {
            throw new IllegalArgumentException("Debe quedar al menos un administrador activo");
        }
        c.nombreCompleto = validarNombre(nombre);
        if (c.rol != rol || c.activo != activo) c.versionSeguridad++;
        c.rol = rol;
        c.activo = activo;
        return perfil(c);
    }

    @Transactional
    void restablecer(Long actor, Long id, String clave) {
        if (actor.equals(id)) throw new IllegalArgumentException("Usa Cambiar contraseña para tu propia cuenta");
        Cuenta c = cuentas.bloquear(id).orElseThrow(CuentaService::noExiste);
        asignarTemporal(c, clave);
        c.versionSeguridad++;
    }

    @Transactional
    void cambiar(Identidad identidad, String actual, String nueva) {
        Cuenta c = cuentaVigente(identidad);
        if (actual == null || actual.length() > 128 || !encoder.matches(actual, c.passwordHash)) {
            throw new IllegalArgumentException("La contraseña actual no es correcta");
        }
        if (actual.equals(nueva)) throw new IllegalArgumentException("La nueva contraseña debe ser distinta");
        validarClave(nueva);
        c.passwordHash = encoder.encode(nueva);
        c.claveTemporalExpiraEn = null;
        c.versionSeguridad++;
    }

    @Transactional
    void revocar(Identidad identidad) {
        cuentaVigente(identidad).versionSeguridad++;
    }

    long cantidad() {
        return cuentas.count();
    }

    private Cuenta cuentaVigente(Identidad identidad) {
        Cuenta c = cuentas.bloquear(identidad.id()).orElseThrow(CuentaService::noExiste);
        if (!c.activo || c.versionSeguridad != identidad.version() || temporalVencida(c)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.UNAUTHORIZED, "La sesión ya no es válida");
        }
        return c;
    }

    private static String validarNombre(String nombre) {
        if (nombre == null || nombre.isBlank() || nombre.strip().length() > 100) {
            throw new IllegalArgumentException("Indica un nombre completo de hasta 100 caracteres");
        }
        return nombre.strip();
    }

    private void asignarTemporal(Cuenta c, String clave) {
        validarClave(clave);
        c.passwordHash = encoder.encode(clave);
        c.claveTemporalExpiraEn = Instant.now().plus(24, ChronoUnit.HOURS);
    }

    private static void validarClave(String clave) {
        if (clave == null || clave.isBlank() || clave.length() < 12 || clave.length() > 128) {
            throw new IllegalArgumentException("La contraseña debe tener entre 12 y 128 caracteres");
        }
    }

    private static RecursoNoEncontradoException noExiste() {
        return new RecursoNoEncontradoException("Usuario no encontrado");
    }
}

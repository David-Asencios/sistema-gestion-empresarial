package com.gestioncomercial.backend.auth;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "usuarios")
class Cuenta {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(nullable = false, length = 100)
    String nombreCompleto;
    @Column(nullable = false, unique = true, length = 50)
    String username;
    @Column(nullable = false, length = 255)
    String passwordHash;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    Rol rol;
    @Column(nullable = false)
    boolean activo = true;
    @Column(nullable = false)
    long versionSeguridad;
    @Column(nullable = false)
    Instant fechaCreacion = Instant.now();
    Instant claveTemporalExpiraEn;

    protected Cuenta() {}
}

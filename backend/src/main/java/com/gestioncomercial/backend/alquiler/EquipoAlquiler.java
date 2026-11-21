package com.gestioncomercial.backend.alquiler;

import jakarta.persistence.*;

import java.time.LocalDate;

@Entity
@Table(name = "equipos_alquiler")
class EquipoAlquiler {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false, unique = true, length = 30)
    String codigo;
    @Column(unique = true, length = 60)
    String serie;
    @Column(nullable = false, length = 100)
    String nombre;
    LocalDate calibracionHasta;
    @Column(nullable = false)
    boolean apto = true;
    @Column(length = 1000)
    String motivoBloqueo;

    protected EquipoAlquiler() {}

    public Long getId() { return id; }
    public String getCodigo() { return codigo; }
    public String getSerie() { return serie; }
}

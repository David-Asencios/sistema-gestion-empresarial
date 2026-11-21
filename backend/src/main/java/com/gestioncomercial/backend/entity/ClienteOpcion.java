package com.gestioncomercial.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "cliente_opciones", indexes = @Index(name = "idx_cliente_opcion", columnList = "cliente_id,tipo,id"))
public class ClienteOpcion {
    public enum Tipo { CONTACTO, DIRECCION }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Cliente cliente;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Tipo tipo;

    @Column(nullable = false, length = 100)
    private String nombre;
    @Column(length = 9)
    private String telefono;
    @Column(length = 9)
    private String telefonoAlternativo;
    @Column(length = 100)
    private String correo;
    @Column(length = 250)
    private String direccion;
    @Column(nullable = false)
    private boolean predeterminada;

    protected ClienteOpcion() {}

    public ClienteOpcion(Cliente cliente, Tipo tipo) {
        this.cliente = cliente;
        this.tipo = tipo;
    }

    public void actualizar(String nombre, String telefono, String telefonoAlternativo, String correo,
                           String direccion, boolean predeterminada) {
        this.nombre = nombre.strip();
        this.telefono = telefono;
        this.telefonoAlternativo = telefonoAlternativo;
        this.correo = correo;
        this.direccion = direccion;
        this.predeterminada = predeterminada;
    }

    public Long getId() { return id; }
    public Tipo getTipo() { return tipo; }
    public String getNombre() { return nombre; }
    public String getTelefono() { return telefono; }
    public String getTelefonoAlternativo() { return telefonoAlternativo; }
    public String getCorreo() { return correo; }
    public String getDireccion() { return direccion; }
    public boolean isPredeterminada() { return predeterminada; }
}

package com.gestioncomercial.backend.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import com.gestioncomercial.backend.service.TextoEnriquecido;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "plantillas_alcance")
public class PlantillaAlcance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String nombre;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String texto;

    @ElementCollection
    @CollectionTable(name = "plantilla_alcance_servicios", joinColumns = @JoinColumn(name = "plantilla_id"))
    @Column(name = "servicio_id", nullable = false)
    private Set<Long> servicios = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "plantilla_alcance_productos", joinColumns = @JoinColumn(name = "plantilla_id"))
    @Column(name = "producto_id", nullable = false)
    private Set<Long> productos = new HashSet<>();

    protected PlantillaAlcance() {
    }

    public PlantillaAlcance(String nombre, String texto, Set<Long> servicios, Set<Long> productos) {
        actualizar(nombre, texto, servicios, productos);
    }

    public void actualizar(String nombre, String texto, Set<Long> servicios, Set<Long> productos) {
        this.nombre = nombre.strip();
        this.texto = TextoEnriquecido.normalizar(texto.strip());
        if (this.texto.isBlank()) throw new IllegalArgumentException("Escribe el texto de la plantilla.");
        if (TextoEnriquecido.longitudTexto(this.texto) > 4000) {
            throw new IllegalArgumentException("La plantilla admite hasta 4000 caracteres de texto.");
        }
        this.servicios.clear();
        this.servicios.addAll(servicios);
        this.productos.clear();
        this.productos.addAll(productos);
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public String getTexto() { return texto; }
    public Set<Long> getServicios() { return servicios; }
    public Set<Long> getProductos() { return productos; }
}

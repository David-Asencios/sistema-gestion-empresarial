
package com.gestioncomercial.backend.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;

@Entity
@Table(name = "cotizaciones")
public class Cotizacion {

    @Version
    @Column(nullable = false)
    private Long version;

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String codigo;

    @Column(name = "fecha_emision", nullable = false)
    private LocalDate fechaEmision = LocalDate.now(ZoneId.of("America/Lima"));

    @Column(name = "fecha_vencimiento")
    private LocalDate fechaVencimiento;

    @Column(name = "vigencia_dias", nullable = false)
    private Integer vigenciaDias = 15;

    @Column(name = "alcance_servicio", columnDefinition = "TEXT")
    private String alcanceServicio;

    @Column(length = 150)
    private String asunto;

    private Boolean pdfAdjunto;
    @Column(length = 100)
    private String referenciaPdf;
    @Column(length = 200)
    private String nombrePdf;

    public boolean isPdfAdjunto() { return Boolean.TRUE.equals(pdfAdjunto); }
    public void setPdfAdjunto(boolean pdfAdjunto) { this.pdfAdjunto = pdfAdjunto; }
    public String getReferenciaPdf() { return referenciaPdf; }
    public void setReferenciaPdf(String referenciaPdf) { this.referenciaPdf = referenciaPdf; }
    public String getNombrePdf() { return nombrePdf; }
    public void setNombrePdf(String nombrePdf) { this.nombrePdf = nombrePdf; }


    @Column(name = "comentario_interno", length = 4000)
    private String comentarioInterno;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoCotizacion estado = EstadoCotizacion.BORRADOR;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal igv = BigDecimal.ZERO;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @Embedded
    private DatosClienteCotizado clienteEmitido;

    @Embedded
    private SeleccionClienteCotizacion seleccionCliente;

    public SeleccionClienteCotizacion getSeleccionCliente() { return seleccionCliente; }

    public void setSeleccionCliente(SeleccionClienteCotizacion seleccion) { this.seleccionCliente = seleccion; }

    public void guardarDatosDeEmision() {
        clienteEmitido = datosClienteDocumento();
    }

    public boolean tieneEmisionArchivada() {
        return clienteEmitido != null;
    }

    public DatosClienteCotizado datosClienteDocumento() {
        if (tieneEmisionArchivada()) return clienteEmitido;
        var datos = DatosClienteCotizado.desde(cliente);
        if (seleccionCliente == null) return datos;
        boolean contactoAlternativo = seleccionCliente.contactoId() != null && seleccionCliente.contactoId() > 0;
        boolean direccionAlternativa = seleccionCliente.direccionId() != null && seleccionCliente.direccionId() > 0;
        return new DatosClienteCotizado(datos.ruc(), datos.razonSocial(),
                contactoAlternativo ? seleccionCliente.contacto() : datos.nombreContacto(),
                contactoAlternativo ? seleccionCliente.telefono() : datos.telefono(),
                contactoAlternativo ? seleccionCliente.correo() : datos.correo(),
                direccionAlternativa ? seleccionCliente.direccion() : datos.direccion());
    }

    public Cotizacion() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCodigo() {
        return codigo;
    }

    public void setCodigo(String codigo) {
        this.codigo = codigo;
    }

    public LocalDate getFechaEmision() {
        return fechaEmision;
    }

    public void setFechaEmision(LocalDate fechaEmision) {
        this.fechaEmision = fechaEmision;
    }

    public LocalDate getFechaVencimiento() {
        return fechaVencimiento;
    }

    public void setFechaVencimiento(LocalDate fechaVencimiento) {
        this.fechaVencimiento = fechaVencimiento;
    }

    public EstadoCotizacion getEstado() {
        return estado;
    }

    public void setEstado(EstadoCotizacion estado) {
        this.estado = estado;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public void setSubtotal(BigDecimal subtotal) {
        this.subtotal = subtotal;
    }

    public BigDecimal getIgv() {
        return igv;
    }

    public void setIgv(BigDecimal igv) {
        this.igv = igv;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public void setTotal(BigDecimal total) {
        this.total = total;
    }

    public Cliente getCliente() {
        return cliente;
    }

    public void setCliente(Cliente cliente) {
        this.cliente = cliente;
    }

    public Integer getVigenciaDias() {
        return vigenciaDias;
    }

    public void setVigenciaDias(Integer vigenciaDias) {
        this.vigenciaDias = vigenciaDias;
    }

    public String getAsunto() {
        return asunto;
    }

    public void setAsunto(String asunto) {
        this.asunto = asunto;
    }

    public String getComentarioInterno() {
        return comentarioInterno;
    }

    public void setComentarioInterno(String comentarioInterno) {
        this.comentarioInterno = comentarioInterno;
    }

    public String getAlcanceServicio() {
        return alcanceServicio;
    }

    public void setAlcanceServicio(String alcanceServicio) {
        this.alcanceServicio = alcanceServicio;
    }
}

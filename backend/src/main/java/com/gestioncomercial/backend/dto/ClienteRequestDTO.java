package com.gestioncomercial.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/** Campos editables del contrato HTTP; los valores iniciales se aplican si se omiten. */
public class ClienteRequestDTO {
    @PositiveOrZero
    private Long version;
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    @Size(max = 11)
    @Pattern(regexp = "[0-9]{11}", message = "El RUC debe tener 11 dígitos")
    private String ruc;

    @NotBlank @Size(max = 100)
    private String razonSocial;

    @Size(max = 100)
    private String nombreComercial;

    @NotBlank @Size(max = 100)
    private String nombreContacto;

    @Size(max = 9)
    private String telefono;

    @Size(max = 9)
    private String telefonoAlternativo;

    @Valid
    private ClienteOpcionesDTO opciones;

    @Email @Size(max = 100)
    private String correo;

    @Size(max = 250)
    private String direccion;

    @NotNull
    private Boolean activo = true;

    public String getRuc() { return ruc; }
    public void setRuc(String ruc) { this.ruc = ruc == null || ruc.isBlank() ? null : ruc.strip(); }

    public String getNombreComercial() { return nombreComercial; }
    public void setNombreComercial(String nombreComercial) { this.nombreComercial = nombreComercial; }
    public String getRazonSocial() { return razonSocial; }
    public void setRazonSocial(String razonSocial) { this.razonSocial = razonSocial; }

    public String getNombreContacto() { return nombreContacto; }
    public void setNombreContacto(String nombreContacto) { this.nombreContacto = nombreContacto; }

    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }

    public String getTelefonoAlternativo() { return telefonoAlternativo; }
    public void setTelefonoAlternativo(String telefonoAlternativo) { this.telefonoAlternativo = telefonoAlternativo; }

    public ClienteOpcionesDTO getOpciones() { return opciones; }
    public void setOpciones(ClienteOpcionesDTO opciones) { this.opciones = opciones; }

    public String getCorreo() { return correo; }
    public void setCorreo(String correo) { this.correo = correo; }

    public String getDireccion() { return direccion; }
    public void setDireccion(String direccion) { this.direccion = direccion; }

    public Boolean getActivo() { return activo; }
    public void setActivo(Boolean activo) { this.activo = activo; }

}

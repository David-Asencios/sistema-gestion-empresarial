package com.gestioncomercial.backend.dto;

import com.gestioncomercial.backend.entity.*;

/** Conversión del contrato HTTP; los cálculos y las reglas permanecen en los servicios. */
public final class CotizacionMapper {
    private CotizacionMapper() {
    }

    public static Cotizacion toEntity(CotizacionRequestDTO request) {
        Cotizacion cotizacion = new Cotizacion();
        cotizacion.setVersion(request.version());
        Cliente cliente = new Cliente();
        cliente.setId(request.cliente().id());
        cotizacion.setCliente(cliente);
        cotizacion.setAsunto(request.asunto());
        cotizacion.setFechaEmision(request.fechaEmision());
        cotizacion.setVigenciaDias(request.vigenciaDias());
        cotizacion.setAlcanceServicio(request.alcanceServicio());
        cotizacion.setSeleccionCliente(new SeleccionClienteCotizacion(
                request.contactoId(), request.direccionId(), null, null, null, null));
        return cotizacion;
    }

    public static DetalleCotizacion toEntity(DetalleCotizacionRequestDTO request) {
        DetalleCotizacion detalle = new DetalleCotizacion();
        Cotizacion cotizacion = new Cotizacion();
        cotizacion.setId(request.cotizacion().id());
        detalle.setCotizacion(cotizacion);
        if (request.servicio() != null) {
            Servicio servicio = new Servicio();
            servicio.setId(request.servicio().id());
            detalle.setServicio(servicio);
        }
        if (request.producto() != null) {
            Producto producto = new Producto();
            producto.setId(request.producto().id());
            detalle.setProducto(producto);
        }
        detalle.setDescripcion(request.descripcion());
        detalle.setCantidad(request.cantidad());
        detalle.setCantidadEquipos(request.cantidadEquipos() == null ? null : request.cantidadEquipos().intValueExact());
        detalle.setDiasAlquiler(request.diasAlquiler() == null ? null : request.diasAlquiler().intValueExact());
        detalle.setPrecioUnitario(request.precioUnitario());
        detalle.setTipoDescuento(request.tipoDescuento());
        detalle.setValorDescuento(request.valorDescuento());
        return detalle;
    }

    public static CotizacionResponseDTO toResponse(Cotizacion cotizacion) {
        Cliente cliente = cotizacion.getCliente();
        var datos = cotizacion.datosClienteDocumento();
        var seleccion = cotizacion.getSeleccionCliente();
        var clienteDto = new ClienteResponseDTO(cliente.getId(), datos.ruc(), datos.razonSocial(),
                datos.nombreContacto(), datos.telefono(), datos.correo(), datos.direccion(), cliente.getActivo(), null, null, cliente.getVersion());
        return new CotizacionResponseDTO(
                cotizacion.getId(), cotizacion.getCodigo(), cotizacion.getFechaEmision(),
                cotizacion.getFechaVencimiento(), cotizacion.getVigenciaDias(),
                cotizacion.getAsunto(), cotizacion.getAlcanceServicio(), cotizacion.getComentarioInterno(),
                cotizacion.getEstado(), cotizacion.getSubtotal(),
                cotizacion.getIgv(), cotizacion.getTotal(), clienteDto, cotizacion.tieneEmisionArchivada(),
                seleccion == null ? null : seleccion.contactoId(), seleccion == null ? null : seleccion.direccionId(),
                cotizacion.isPdfAdjunto(), cotizacion.getReferenciaPdf(), cotizacion.getNombrePdf(), cotizacion.getVersion());
    }

    public static DetalleCotizacionResponseDTO toResponse(DetalleCotizacion detalle) {
        Servicio servicio = detalle.getServicio();
        Producto producto = detalle.getProducto();
        var servicioDTO = servicio == null ? null : new DetalleCotizacionResponseDTO.ConceptoDTO(
                servicio.getId(), servicio.getNombre(), servicio.getDescripcion(),
                servicio.getPrecioReferencial(), servicio.getActivo());
        var productoDTO = producto == null ? null : new DetalleCotizacionResponseDTO.ConceptoDTO(
                producto.getId(), producto.getNombre(), producto.getDescripcion(),
                producto.getPrecioReferencial(), producto.getActivo());
        return new DetalleCotizacionResponseDTO(
                detalle.getId(), detalle.getDescripcion(), detalle.getCantidad(),
                detalle.getPrecioUnitario(), detalle.getCantidadEquipos(),
                detalle.getDiasAlquiler(), detalle.getTipoDescuento(), detalle.getValorDescuento(),
                detalle.getDescuentoUnitario(), detalle.getDescuentoTotal(), detalle.getSubtotal(),
                toResponse(detalle.getCotizacion()), servicioDTO, productoDTO);
    }
}

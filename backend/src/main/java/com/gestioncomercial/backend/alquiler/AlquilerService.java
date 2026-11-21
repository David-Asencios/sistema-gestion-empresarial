package com.gestioncomercial.backend.alquiler;

import com.gestioncomercial.backend.dto.PaginaResponseDTO;
import com.gestioncomercial.backend.entity.Cotizacion;
import com.gestioncomercial.backend.entity.DetalleCotizacion;
import com.gestioncomercial.backend.entity.EstadoCotizacion;
import com.gestioncomercial.backend.exception.RecursoNoEncontradoException;
import com.gestioncomercial.backend.repository.CotizacionRepository;
import com.gestioncomercial.backend.repository.DetalleCotizacionRepository;
import org.hibernate.Hibernate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.gestioncomercial.backend.alquiler.UnidadAlquiler.Estado.*;

@Service
class AlquilerService {
    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final List<UnidadAlquiler.Estado> ACTIVOS = List.of(PROGRAMADA, ENTREGADA);
    private final EquipoAlquilerRepository equipos;
    private final UnidadAlquilerRepository unidades;
    private final DetalleCotizacionRepository detalles;
    private final CotizacionRepository cotizaciones;

    AlquilerService(EquipoAlquilerRepository equipos, UnidadAlquilerRepository unidades,
                    DetalleCotizacionRepository detalles, CotizacionRepository cotizaciones) {
        this.equipos = equipos;
        this.unidades = unidades;
        this.detalles = detalles;
        this.cotizaciones = cotizaciones;
    }

    @Transactional(readOnly = true)
    List<Equipo> equipos() {
        var proxima = new HashMap<Long, UnidadAlquiler>();
        var alquilados = new HashSet<Long>();
        for (var unidad : unidades.agenda(ACTIVOS)) {
            if (unidad.estado == ENTREGADA) alquilados.add(unidad.equipo.getId());
            else proxima.putIfAbsent(unidad.equipo.getId(), unidad);
        }
        return equipos.findAllByOrderByCodigoAsc().stream()
                .map(e -> equipo(e, alquilados.contains(e.id), proxima.get(e.id))).toList();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Equipo guardarEquipo(Long id, AlquilerController.FichaEquipo ficha) {
        var equipo = id == null ? new EquipoAlquiler() : bloquearEquipo(id);
        boolean alquilado = id != null && estaAlquilado(id);
        if (alquilado && equipo.apto != ficha.apto()) {
            throw new IllegalArgumentException("Registra la condición al devolver el equipo.");
        }
        equipo.codigo = ficha.codigo().strip().toUpperCase(Locale.ROOT);
        equipo.serie = texto(ficha.serie());
        equipo.nombre = ficha.nombre().strip();
        equipo.calibracionHasta = ficha.calibracionHasta();
        equipo.apto = ficha.apto();
        equipo.motivoBloqueo = equipo.apto ? null : motivo(ficha.motivoBloqueo());
        return equipo(equipos.saveAndFlush(equipo), alquilado, null);
    }

    @Transactional(readOnly = true)
    PaginaResponseDTO<Alquiler> listar(Long cotizacionId, UnidadAlquiler.Estado estado, int pagina) {
        if (pagina < 0) throw new IllegalArgumentException("La página debe ser mayor o igual a cero.");
        var solicitud = PageRequest.of(pagina, 15, Sort.by(Sort.Order.asc("entregaPrevista"), Sort.Order.asc("id")));
        var paginaAlquileres = unidades.listar(cotizacionId, estado, solicitud);
        if (paginaAlquileres.isEmpty()) {
            return PaginaResponseDTO.desde(paginaAlquileres.map(this::alquiler));
        }
        var ids = paginaAlquileres.stream().map(u -> u.equipo.getId()).distinct().toList();
        var alquilados = new HashSet<>(unidades.buscarEquiposPorEstado(ENTREGADA, ids));
        return PaginaResponseDTO.desde(paginaAlquileres.map(u -> alquiler(u, alquilados.contains(u.equipo.getId()))));
    }

    @Transactional(readOnly = true)
    List<Item> items(Long id) {
        var cotizacion = cotizaciones.buscarPorIdConCliente(id).orElseThrow(() -> noEncontrado("cotización"));
        validarAceptada(cotizacion);
        var lineas = detalles.listarPorCodigoCotizacion(cotizacion.getCodigo()).stream()
                .filter(AlquilerService::esAlquiler).toList();
        if (lineas.isEmpty()) return List.of();
        var cantidades = new HashMap<Long, Long>();
        unidades.contarAsignadasPorCotizacion(id, CANCELADA)
                .forEach(fila -> cantidades.put(fila.getDetalleId(), fila.getCantidad()));
        return lineas.stream()
                .map(d -> new Item(d.getId(), d.getDescripcion(), d.getCantidadEquipos(), d.getDiasAlquiler(),
                        cantidades.getOrDefault(d.getId(), 0L), cotizacion.getCodigo(), cotizacion.datosClienteDocumento().razonSocial()))
                .toList();
    }

    @Transactional(readOnly = true)
    List<Equipo> disponibles(Long detalleId, LocalDateTime inicio, LocalDateTime fin, Long excepto) {
        validarIntervalo(inicio, fin);
        detalleAlquiler(detalleId);
        var candidatos = equipos.disponibles(ACTIVOS, inicio, fin, excepto);
        if (candidatos.isEmpty()) return List.of();
        var ids = candidatos.stream().map(EquipoAlquiler::getId).toList();
        var alquilados = new HashSet<>(unidades.buscarEquiposPorEstado(ENTREGADA, ids));
        return candidatos.stream()
                .map(e -> equipo(e, alquilados.contains(e.id), null)).toList();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    List<Alquiler> programar(AlquilerController.Programacion datos) {
        validarIntervalo(datos.entregaPrevista(), datos.devolucionPrevista());
        Long cotizacionId = detalles.buscarCotizacionId(datos.detalleId()).orElseThrow(() -> noEncontrado("ítem"));
        cotizaciones.buscarPorIdParaActualizar(cotizacionId).orElseThrow(() -> noEncontrado("cotización"));
        var detalle = detalleAlquiler(datos.detalleId());
        var ids = datos.equipos().stream().distinct().sorted().toList();
        if (ids.size() != datos.equipos().size()) {
            throw new IllegalArgumentException("Selecciona unidades distintas.");
        }
        if (asignadas(detalle.getId()) + ids.size() > detalle.getCantidadEquipos()) {
            throw new IllegalArgumentException("La cantidad asignada supera la cantidad cotizada.");
        }
        var bloqueados = ids.stream().map(this::bloquearEquipo).toList();
        return bloqueados.stream().map(equipo -> {
            validarEquipo(equipo, datos.entregaPrevista(), datos.devolucionPrevista(), null);
            return alquiler(unidades.save(new UnidadAlquiler(equipo, detalle, datos.entregaPrevista(), datos.devolucionPrevista())));
        }).toList();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Alquiler reprogramar(Long id, AlquilerController.Reprogramacion datos) {
        validarIntervalo(datos.entregaPrevista(), datos.devolucionPrevista());
        var unidad = bloquearUnidad(id, PROGRAMADA);
        Map<Long, EquipoAlquiler> bloqueados = new HashMap<>();
        for (Long equipoId : List.of(unidad.equipo.getId(), datos.equipoId()).stream().distinct().sorted().toList()) {
            bloqueados.put(equipoId, bloquearEquipo(equipoId));
        }
        var equipo = bloqueados.get(datos.equipoId());
        validarEquipo(equipo, datos.entregaPrevista(), datos.devolucionPrevista(), unidad.id);
        unidad.equipo = equipo;
        unidad.entregaPrevista = datos.entregaPrevista();
        unidad.devolucionPrevista = datos.devolucionPrevista();
        return alquiler(unidad);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Alquiler entregar(Long id, String recibidoPor) {
        var unidad = bloquearUnidad(id, PROGRAMADA);
        var equipo = bloquearEquipo(unidad.equipo.getId());
        if (estaAlquilado(equipo.id)) {
            throw new IllegalArgumentException("El equipo sigue con otro cliente. Registra su devolución o asigna otra unidad.");
        }
        var ahora = LocalDateTime.now(LIMA);
        if (!ahora.isBefore(unidad.devolucionPrevista)) {
            throw new IllegalArgumentException("Actualiza la fecha prevista de devolución antes de registrar la entrega.");
        }
        var inicio = ahora.isBefore(unidad.entregaPrevista) ? ahora : unidad.entregaPrevista;
        validarEquipo(equipo, inicio, unidad.devolucionPrevista, unidad.id);
        unidad.estado = ENTREGADA;
        unidad.entregaReal = ahora;
        unidad.recibidoPor = recibidoPor.strip();
        return alquiler(unidad);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Alquiler devolver(Long id, AlquilerController.Devolucion datos) {
        var unidad = bloquearUnidad(id, ENTREGADA);
        var equipo = bloquearEquipo(unidad.equipo.getId());
        var observacion = datos.apto() ? texto(datos.observacion()) : motivo(datos.observacion());
        unidad.estado = DEVUELTA;
        unidad.devolucionReal = LocalDateTime.now(LIMA);
        unidad.devueltoApto = datos.apto();
        unidad.observacionDevolucion = observacion;
        equipo.apto = datos.apto();
        equipo.motivoBloqueo = datos.apto() ? null : observacion;
        return alquiler(unidad);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Alquiler cancelar(Long id) {
        var unidad = bloquearUnidad(id, PROGRAMADA);
        bloquearEquipo(unidad.equipo.getId());
        unidad.estado = CANCELADA;
        return alquiler(unidad);
    }

    private long asignadas(Long detalleId) {
        return unidades.countByDetalleIdAndEstadoNot(detalleId, CANCELADA);
    }

    private boolean estaAlquilado(Long equipoId) {
        return unidades.existsByEquipoIdAndEstado(equipoId, ENTREGADA);
    }

    private EquipoAlquiler bloquearEquipo(Long id) {
        return Hibernate.unproxy(equipos.bloquear(id).orElseThrow(() -> noEncontrado("equipo")), EquipoAlquiler.class);
    }

    private UnidadAlquiler bloquearUnidad(Long id, UnidadAlquiler.Estado estado) {
        var unidad = unidades.bloquear(id).orElseThrow(() -> noEncontrado("alquiler"));
        if (unidad.estado != estado) throw new IllegalArgumentException("El estado actual del alquiler no permite esta acción.");
        return unidad;
    }

    private DetalleCotizacion detalleAlquiler(Long id) {
        var detalle = detalles.buscarPorIdConRelaciones(id).orElseThrow(() -> noEncontrado("ítem"));
        validarAceptada(detalle.getCotizacion());
        if (!esAlquiler(detalle)) throw new IllegalArgumentException("El ítem debe tener equipos y días de alquiler.");
        return detalle;
    }

    private static boolean esAlquiler(DetalleCotizacion detalle) {
        return detalle.getCantidadEquipos() != null && detalle.getDiasAlquiler() != null;
    }

    private static void validarAceptada(Cotizacion cotizacion) {
        if (cotizacion.getEstado() != EstadoCotizacion.ACEPTADA) {
            throw new IllegalArgumentException("El alquiler requiere una cotización aceptada.");
        }
    }

    private static void validarIntervalo(LocalDateTime inicio, LocalDateTime fin) {
        if (!fin.isAfter(inicio)) throw new IllegalArgumentException("La devolución prevista debe ser posterior a la entrega.");
    }

    private void validarEquipo(EquipoAlquiler equipo, LocalDateTime inicio, LocalDateTime fin, Long excepto) {
        if (!equipo.apto) throw new IllegalArgumentException("El equipo " + equipo.codigo + " está bloqueado.");
        if (unidades.cruces(equipo.id, ACTIVOS, inicio, fin, excepto) > 0) {
            throw new IllegalArgumentException("El equipo " + equipo.codigo + " tiene un alquiler programado en ese horario.");
        }
    }

    private static String texto(String texto) { return texto == null || texto.isBlank() ? null : texto.strip(); }

    private static String motivo(String texto) {
        String motivo = texto(texto);
        if (motivo == null) throw new IllegalArgumentException("Indica el motivo del bloqueo del equipo.");
        return motivo;
    }

    private static RecursoNoEncontradoException noEncontrado(String recurso) {
        return new RecursoNoEncontradoException("No se encontró el registro de " + recurso + ".");
    }

    record Equipo(Long id, String codigo, String serie, String nombre,
                  LocalDate calibracionHasta, boolean apto, String motivoBloqueo, String estado,
                  LocalDateTime proximaEntrega, String proximoCliente) {}
    record Item(Long id, String descripcion, int cantidad, int dias, long asignadas, String codigo, String cliente) {}
    record Alquiler(Long id, Long detalleId, Long cotizacionId, String cotizacion, String cliente, String contacto, String descripcion,
                    Long equipoId, String equipo, String serie, UnidadAlquiler.Estado estado, boolean equipoAlquilado,
                    LocalDateTime entregaPrevista, LocalDateTime devolucionPrevista, LocalDateTime entregaReal,
                    LocalDateTime devolucionReal, String recibidoPor, Boolean devueltoApto, String observacion) {}

    private static Equipo equipo(EquipoAlquiler e, boolean alquilado, UnidadAlquiler proximo) {
        return new Equipo(e.id, e.codigo, e.serie, e.nombre, e.calibracionHasta, e.apto, e.motivoBloqueo,
                alquilado ? "ALQUILADO" : "DISPONIBLE", proximo == null ? null : proximo.entregaPrevista,
                proximo == null ? null : proximo.detalle.getCotizacion().datosClienteDocumento().razonSocial());
    }

    private Alquiler alquiler(UnidadAlquiler u) {
        return alquiler(u, estaAlquilado(u.equipo.getId()));
    }

    private static Alquiler alquiler(UnidadAlquiler u, boolean equipoAlquilado) {
        var cotizacion = u.detalle.getCotizacion();
        var cliente = cotizacion.datosClienteDocumento();
        return new Alquiler(u.id, u.detalle.getId(), cotizacion.getId(), cotizacion.getCodigo(),
                cliente.razonSocial(), cliente.nombreContacto(), u.descripcion, u.equipo.getId(), u.equipo.getCodigo(), u.equipo.getSerie(),
                u.estado, equipoAlquilado, u.entregaPrevista, u.devolucionPrevista, u.entregaReal, u.devolucionReal, u.recibidoPor,
                u.devueltoApto, u.observacionDevolucion);
    }
}

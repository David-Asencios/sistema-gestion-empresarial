package com.gestioncomercial.backend.seguimiento;

import com.gestioncomercial.backend.auth.EquipoComercial;
import com.gestioncomercial.backend.auth.EquipoComercial.Integrante;
import com.gestioncomercial.backend.entity.Cotizacion;
import com.gestioncomercial.backend.entity.EstadoCotizacion;
import com.gestioncomercial.backend.exception.ConflictoConcurrenteException;
import com.gestioncomercial.backend.exception.RecursoNoEncontradoException;
import com.gestioncomercial.backend.repository.CotizacionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

import static com.gestioncomercial.backend.seguimiento.GestionCotizacion.Tipo.*;

@Service
public class SeguimientoService {
    private static final ZoneId ZONA_COMERCIAL = ZoneId.of("America/Lima");

    record Evento(Long id, String tipo, Instant momento, String autor, String nota,
                  LocalDate fecha, String accion, Long responsableId, String responsable) {
        static Evento desde(GestionCotizacion gestion) {
            return new Evento(gestion.id, gestion.tipo.name(), gestion.momento, gestion.autor, gestion.nota,
                    gestion.fecha, gestion.accion, gestion.responsableId, gestion.responsable);
        }
    }

    record Pendiente(Long cotizacionId, String codigo, String cliente, Evento gestion) {}
    record Bandeja(LocalDate hoy, List<Pendiente> pendientes) {}

    private final GestionCotizacionRepository gestiones;
    private final CotizacionRepository cotizaciones;
    private final EquipoComercial equipo;

    SeguimientoService(GestionCotizacionRepository gestiones, CotizacionRepository cotizaciones,
                       EquipoComercial equipo) {
        this.gestiones = gestiones;
        this.cotizaciones = cotizaciones;
        this.equipo = equipo;
    }

    @Transactional(readOnly = true)
    public Bandeja bandeja() {
        return new Bandeja(LocalDate.now(ZONA_COMERCIAL), gestiones.pendientes(EstadoCotizacion.ENVIADA).stream()
                .map(g -> new Pendiente(g.cotizacion.getId(), g.cotizacion.getCodigo(),
                        g.cotizacion.datosClienteDocumento().razonSocial(), Evento.desde(g)))
                .toList());
    }

    @Transactional(readOnly = true)
    public List<Evento> historial(Long cotizacionId) {
        return gestiones.findByCotizacionIdOrderByIdDesc(cotizacionId).stream().map(Evento::desde).toList();
    }

    @Transactional
    public void registrar(Long id, Long ultimoId, LocalDate fecha, String accion, Long responsableId, String nota) {
        Cotizacion cotizacion = enviada(id);
        GestionCotizacion ultima = ultimaGestion(id, ultimoId);
        boolean activo = ultima != null && ultima.fecha != null;
        if (activo && (nota == null || nota.isBlank())) {
            throw new IllegalArgumentException("Indica el resultado de la gestión.");
        }
        Integrante autor = autorActual();
        Integrante responsable = responsableId == null ? autor : equipo.activo(responsableId)
                .orElseThrow(() -> new IllegalArgumentException("Selecciona un responsable activo."));
        gestiones.save(new GestionCotizacion(cotizacion, activo ? GESTION : APERTURA, autor, nota,
                fecha, accion.strip(), responsable));
    }

    @Transactional
    public void cerrar(Long id, Long ultimoId, String nota) {
        Cotizacion cotizacion = enviada(id);
        GestionCotizacion ultima = ultimaGestion(id, ultimoId);
        if (ultima == null || ultima.fecha == null) {
            throw new IllegalArgumentException("La cotización no tiene un seguimiento activo.");
        }
        guardarCierre(cotizacion, autorActual(), nota);
    }

    // El cambio de estado comercial ya tiene bloqueada la misma fila de cotización.
    @Transactional
    public void cerrarPorEstado(Cotizacion cotizacion, EstadoCotizacion estado) {
        if (estado == EstadoCotizacion.ENVIADA) return;
        gestiones.findFirstByCotizacionIdOrderByIdDesc(cotizacion.getId())
                .filter(gestion -> gestion.fecha != null)
                .ifPresent(gestion -> guardarCierre(cotizacion, equipo.actual().orElse(null),
                        "Cotización marcada como " + estado.name().toLowerCase(java.util.Locale.ROOT) + "."));
    }

    private void guardarCierre(Cotizacion cotizacion, Integrante autor, String nota) {
        gestiones.save(new GestionCotizacion(cotizacion, CIERRE, autor, nota, null, null, null));
    }

    private Cotizacion enviada(Long id) {
        Cotizacion cotizacion = cotizaciones.buscarPorIdParaActualizar(id).orElseThrow(
                () -> new RecursoNoEncontradoException("No se encontró la cotización."));
        if (cotizacion.getEstado() != EstadoCotizacion.ENVIADA) {
            throw new IllegalArgumentException("El seguimiento está disponible para cotizaciones enviadas.");
        }
        return cotizacion;
    }

    private GestionCotizacion ultimaGestion(Long id, Long ultimoId) {
        GestionCotizacion ultima = gestiones.findFirstByCotizacionIdOrderByIdDesc(id).orElse(null);
        if (!Objects.equals(ultimoId, ultima == null ? null : ultima.id)) {
            throw new ConflictoConcurrenteException("El seguimiento cambió desde que abriste la cotización.");
        }
        return ultima;
    }

    private Integrante autorActual() {
        return equipo.actual().orElseThrow(() -> new IllegalArgumentException("Se requiere una cuenta activa."));
    }
}

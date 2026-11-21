package com.gestioncomercial.backend.alquiler;

import com.gestioncomercial.backend.entity.*;
import com.gestioncomercial.backend.service.PlantillaAlcanceService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static com.gestioncomercial.backend.alquiler.UnidadAlquiler.Estado.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:consultas_lote;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "logging.level.org.hibernate.stat=OFF",
        "logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=OFF"})
@ActiveProfiles("test")
@Transactional
class ConsultasPorLoteIntegrationTests {
    // La misma batería puede repetirse en MySQL, siempre sobre una base vacía
    // de ensayo ya migrada y con credenciales DML limitadas a esa base.
    @DynamicPropertySource
    static void mysqlDeEnsayo(DynamicPropertyRegistry props) {
        String url=System.getenv("CONSULTAS_MYSQL_URL");
        if(url==null) return;
        if(!url.matches("jdbc:mysql://127\\.0\\.0\\.1:33319/sistema_gestion_comercial_consultas_[0-9_]+(?:\\?.*)?")) {
            throw new IllegalArgumentException("Las pruebas requieren una base desechable de consultas.");
        }
        props.add("spring.datasource.url", () -> url);
        props.add("spring.datasource.username", () -> System.getenv("CONSULTAS_MYSQL_USERNAME"));
        props.add("spring.datasource.password", () -> System.getenv("CONSULTAS_MYSQL_PASSWORD"));
        props.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        props.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        props.add("spring.sql.init.mode", () -> "never");
    }

    private static final LocalDateTime INICIO = LocalDateTime.of(2035, 1, 10, 8, 0);
    private static final LocalDateTime FIN = INICIO.plusDays(2);
    @Autowired EntityManager em;
    @Autowired EntityManagerFactory emf;
    @Autowired AlquilerService alquileres;
    @Autowired PlantillaAlcanceService plantillas;

    @ParameterizedTest @ValueSource(ints = {1, 30})
    void disponiblesNoConsultaCadaEquipo(int cantidad) {
        var detalle = detalle(cotizacion(), "Alquiler", 100);
        for (int i=0;i<cantidad;i++) equipo(i, true);
        long id=detalle.getId();
        var resultado=medir("disponibles-"+cantidad, () -> alquileres.disponibles(id, INICIO, FIN, null), 3);
        assertThat(resultado).hasSize(cantidad)
                .allSatisfy(e -> assertThat(e.estado()).isEqualTo("DISPONIBLE"));
        assertThat(resultado).extracting(AlquilerService.Equipo::codigo).isSorted();
    }

    @ParameterizedTest @ValueSource(ints = {1, 20})
    void itemsCuentaEnLoteSinContarCancelaciones(int cantidad) {
        var c=cotizacion();
        var e=equipo(1,true);
        for(int i=0;i<cantidad;i++){
            var d=detalle(c,"Ítem "+i,10);
            unidad(e,d,PROGRAMADA,INICIO,FIN);
            unidad(e,d,ENTREGADA,INICIO.minusDays(5),INICIO.minusDays(3));
            unidad(e,d,DEVUELTA,INICIO.minusDays(10),INICIO.minusDays(8));
            unidad(e,d,CANCELADA,INICIO,FIN);
        }
        detalle(c,"Sin asignaciones",2);
        long id=c.getId();
        var resultado=medir("items-"+cantidad, () -> alquileres.items(id),3);
        assertThat(resultado).hasSize(cantidad+1);
        assertThat(resultado).filteredOn(i -> !i.descripcion().equals("Sin asignaciones"))
                .allSatisfy(i -> assertThat(i.asignadas()).isEqualTo(3));
        assertThat(resultado).filteredOn(i -> i.descripcion().equals("Sin asignaciones"))
                .allSatisfy(i -> assertThat(i.asignadas()).isZero());
    }

    @ParameterizedTest @ValueSource(ints = {1, 25})
    void plantillasCargaAmbasColeccionesSinProductoCartesiano(int cantidad) {
        var servicio=new Servicio(); servicio.setNombre("Servicio"); servicio.setPrecioReferencial(BigDecimal.TEN); em.persist(servicio);
        var otro=new Servicio(); otro.setNombre("Otro"); otro.setPrecioReferencial(BigDecimal.TEN); em.persist(otro);
        var producto=new Producto(); producto.setNombre("Producto"); producto.setPrecioReferencial(BigDecimal.TEN); em.persist(producto);
        var otroProducto=new Producto(); otroProducto.setNombre("Otro"); otroProducto.setPrecioReferencial(BigDecimal.TEN); em.persist(otroProducto);
        for(int i=0;i<cantidad;i++) em.persist(new PlantillaAlcance("Medición "+String.format("%03d",i),
                "Alcances",Set.of(servicio.getId(),otro.getId()),Set.of(producto.getId(),otroProducto.getId())));
        em.persist(new PlantillaAlcance("Vacía","Sin asociaciones",Set.of(),Set.of()));
        var resultado=medir("plantillas-"+cantidad, plantillas::listar,2);
        assertThat(resultado).filteredOn(p -> p.nombre().startsWith("Medición")).hasSize(cantidad)
                .allSatisfy(p -> {
                    assertThat(p.servicios()).containsExactlyInAnyOrder(servicio.getId(),otro.getId());
                    assertThat(p.productos()).containsExactlyInAnyOrder(producto.getId(),otroProducto.getId());
                });
        assertThat(resultado).filteredOn(p -> p.nombre().equals("Vacía")).singleElement()
                .satisfies(p -> {assertThat(p.servicios()).isEmpty();assertThat(p.productos()).isEmpty();});
        assertThat(resultado).extracting(p -> p.nombre()).isSorted();
    }

    @Test
    void disponibilidadConservaCrucesLimitesEstadosYExclusionDeLaPropiaUnidad() {
        var d=detalle(cotizacion(),"Alquiler",100);
        var solapado=equipo(1,true); var entregado=equipo(2,true); var adyacente=equipo(3,true);
        var cancelado=equipo(4,true); var devuelto=equipo(5,true); equipo(6,false);
        var propia=unidad(solapado,d,PROGRAMADA,INICIO,FIN);
        unidad(entregado,d,ENTREGADA,INICIO.minusDays(7),INICIO.minusDays(5));
        unidad(adyacente,d,PROGRAMADA,INICIO.minusDays(2),INICIO);
        unidad(adyacente,d,PROGRAMADA,FIN,FIN.plusDays(2));
        unidad(cancelado,d,CANCELADA,INICIO,FIN);
        unidad(devuelto,d,DEVUELTA,INICIO,FIN);
        long id=d.getId(), propiaId=propia.id;
        em.flush();em.clear();
        var resultado=alquileres.disponibles(id,INICIO,FIN,null);
        assertThat(resultado).extracting(AlquilerService.Equipo::id)
                .containsExactly(entregado.id,adyacente.id,cancelado.id,devuelto.id);
        assertThat(resultado.getFirst().estado()).isEqualTo("ALQUILADO");
        assertThat(alquileres.disponibles(id,INICIO,FIN,propiaId)).extracting(AlquilerService.Equipo::id).contains(solapado.id);
        // El equipo entregado fuera de ese intervalo sigue apareciendo como ALQUILADO;
        // la búsqueda por fechas y el estado físico son conceptos distintos.
    }

    @Test
    void validaCotizacionEIntervaloInclusoSinEquipos() {
        var c=cotizacion(); c.setEstado(EstadoCotizacion.BORRADOR);
        var d=detalle(c,"Alquiler",1);
        em.flush();em.clear();
        assertThatThrownBy(() -> alquileres.disponibles(d.getId(),INICIO,INICIO,null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("posterior");
        assertThatThrownBy(() -> alquileres.disponibles(d.getId(),INICIO,FIN,null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("aceptada");
    }

    @Test
    void sinEquiposYSinLineasDeAlquilerRespondeVacio() {
        var c=cotizacion();var d=detalle(c,"Alquiler",1);
        long id=d.getId();
        assertThat(medir("sin-equipos", () -> alquileres.disponibles(id,INICIO,FIN,null),2)).isEmpty();
        d=em.find(DetalleCotizacion.class,id);d.setCantidadEquipos(null);d.setDiasAlquiler(null);
        long cotizacionId=c.getId();
        assertThat(medir("sin-items", () -> alquileres.items(cotizacionId),2)).isEmpty();
    }

    @Test
    void programarSigueRechazandoUnEquipoConCruceYElExcesoDeCantidad() {
        var d=detalle(cotizacion(),"Alquiler",1);var a=equipo(1,true);var b=equipo(2,true);
        unidad(a,d,PROGRAMADA,INICIO,FIN);
        assertThatThrownBy(() -> alquileres.programar(new AlquilerController.Programacion(d.getId(),List.of(b.id),INICIO,FIN)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("cantidad");
        var otro=detalle(cotizacion(),"Otro alquiler",1);
        assertThatThrownBy(() -> alquileres.programar(new AlquilerController.Programacion(otro.getId(),List.of(a.id),INICIO,FIN)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("horario");
    }

    private <T> T medir(String caso, Supplier<T> consulta, long maximo) {
        em.flush(); em.clear();
        Statistics stats=emf.unwrap(SessionFactory.class).getStatistics();stats.clear();
        T resultado=consulta.get();
        long numero=stats.getPrepareStatementCount();
        System.out.println("CONSULTAS "+caso+"="+numero);
        assertThat(numero).as(caso+" debe mantener consultas acotadas").isLessThanOrEqualTo(maximo);
        return resultado;
    }

    private Cotizacion cotizacion() {
        var cliente=new Cliente();cliente.setRazonSocial("Cliente de ensayo");cliente.setNombreContacto("Contacto");em.persist(cliente);
        var c=new Cotizacion();c.setCodigo("ENSAYO-"+cliente.getId());c.setCliente(cliente);c.setEstado(EstadoCotizacion.ACEPTADA);em.persist(c);
        return c;
    }
    private DetalleCotizacion detalle(Cotizacion c,String nombre,int cantidad) {
        var d=new DetalleCotizacion();d.setDescripcion(nombre);d.setCotizacion(c);d.setCantidad(BigDecimal.ONE);
        d.setPrecioUnitario(BigDecimal.TEN);d.setCantidadEquipos(cantidad);d.setDiasAlquiler(2);em.persist(d);return d;
    }
    private EquipoAlquiler equipo(int numero,boolean apto) {
        var e=new EquipoAlquiler();e.codigo=String.format("EQ-%03d",numero);e.nombre="Equipo";e.apto=apto;em.persist(e);return e;
    }
    private UnidadAlquiler unidad(EquipoAlquiler e,DetalleCotizacion d,UnidadAlquiler.Estado estado,LocalDateTime inicio,LocalDateTime fin) {
        var u=new UnidadAlquiler(e,d,inicio,fin);u.estado=estado;em.persist(u);return u;
    }
}

package com.gestioncomercial.backend;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.http.MediaType;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.json.JsonMapper;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${VERSION_TEST_URL:jdbc:h2:mem:versiones_edicion;MODE=MySQL;DB_CLOSE_DELAY=-1}",
        "spring.datasource.driver-class-name=${VERSION_TEST_DRIVER:org.h2.Driver}",
        "spring.datasource.username=${VERSION_TEST_USERNAME:sa}",
        "spring.datasource.password=${VERSION_TEST_PASSWORD:}",
        "spring.jpa.hibernate.ddl-auto=${VERSION_TEST_DDL:create-drop}",
        "spring.sql.init.mode=${VERSION_TEST_INIT:always}"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class VersionEdicionIntegrationTests {
    @Autowired MockMvc mvc;
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void clienteAntiguoNoSobrescribeDireccionNiContactos() throws Exception {
        var inicial = crearCliente();
        long id = numero(inicial, "id"), version = numero(inicial, "version");
        var a = new HashMap<String,Object>(inicial);
        a.put("direccion", "Dirección de Ana");
        a.put("opciones", Map.of("contactos", List.of(Map.of("nombre", "Nuevo contacto", "predeterminada", true)), "direcciones", List.of()));
        guardar("/api/clientes/" + id, a, 200);
        var b = new HashMap<String,Object>(inicial);
        b.put("nombreContacto", "Cambio de Luis");
        b.put("opciones", Map.of("contactos", List.of(), "direcciones", List.of()));
        var conflicto = guardar("/api/clientes/" + id, b, 409);
        assertThat(JsonPath.<String>read(texto(conflicto), "$.codigo")).isEqualTo("VERSION_DESACTUALIZADA");
        var actual = leer("/api/clientes/" + id);
        assertThat(actual.get("direccion")).isEqualTo("Dirección de Ana");
        assertThat(actual.get("nombreContacto")).isEqualTo("Contacto original");
        assertThat(numero(actual,"version")).isGreaterThan(version);
        mvc.perform(get("/api/clientes/{id}/opciones",id)).andExpect(jsonPath("$.contactos.length()").value(1));
        guardar("/api/clientes/" + id, b, 409);
    }

    @Test
    void cabeceraYComentarioDetectanEdicionesAntiguas() throws Exception {
        long cid = numero(crearCliente(),"id");
        var inicial = crear("/api/cotizaciones",Map.of("cliente",Map.of("id",cid),"asunto","Original"));
        long id=numero(inicial,"id"),v=numero(inicial,"version");
        guardar("/api/cotizaciones/"+id,Map.of("cliente",Map.of("id",cid),"version",v,"asunto","De Ana"),200);
        guardar("/api/cotizaciones/"+id,Map.of("cliente",Map.of("id",cid),"version",v,"asunto","De Luis"),409);
        var actual=leer("/api/cotizaciones/"+id);
        assertThat(actual.get("asunto")).isEqualTo("De Ana");
        long vigente=numero(actual,"version");
        mvc.perform(patch("/api/cotizaciones/{id}/comentario-interno",id).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("version",vigente,"comentarioInterno","Comentario nuevo"))))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/cotizaciones/{id}/comentario-interno",id).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("version",vigente,"comentarioInterno","Comentario viejo"))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("VERSION_DESACTUALIZADA"));
        guardar("/api/cotizaciones/"+id,Map.of("cliente",Map.of("id",cid),"version",vigente,"asunto","Viejo"),409);
        assertThat(leer("/api/cotizaciones/"+id).get("comentarioInterno")).isEqualTo("Comentario nuevo");
    }

    @Test
    void versionEsObligatoriaEnEdicionPeroNoEnAlta() throws Exception {
        long cid=numero(crearCliente(),"id");
        guardar("/api/clientes/"+cid,Map.of("razonSocial","Intento","nombreContacto","Contacto"),400);
        var cot=crear("/api/cotizaciones",Map.of("cliente",Map.of("id",cid),"version",999));
        assertThat(numero(cot,"version")).isZero();
        long id=numero(cot,"id");
        guardar("/api/cotizaciones/"+id,Map.of("cliente",Map.of("id",cid)),400);
        mvc.perform(patch("/api/cotizaciones/{id}/comentario-interno",id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"comentarioInterno\":\"sin versión\"}")).andExpect(status().isBadRequest());
        assertThat(leer("/api/clientes/"+cid).get("razonSocial")).isEqualTo("Cliente");
    }

    @Test
    void dosGuardadosSimultaneosTienenUnSoloGanador() throws Exception {
        var cliente=crearCliente();long id=numero(cliente,"id"),v=numero(cliente,"version");
        var inicio=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            List<Future<Integer>> resultados=new ArrayList<>();
            for(String direccion:List.of("Dirección A","Dirección B")) {
                resultados.add(pool.submit(()-> {
                    inicio.await();
                    return mvc.perform(put("/api/clientes/{id}",id).contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("razonSocial","Cliente","nombreContacto","Contacto original","version",v,"direccion",direccion))))
                            .andReturn().getResponse().getStatus();
                }));
            }
            inicio.countDown();
            assertThat(List.of(resultados.get(0).get(15,TimeUnit.SECONDS),resultados.get(1).get(15,TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200,409);
        }
        assertThat(numero(leer("/api/clientes/"+id),"version")).isGreaterThan(v);
    }

    @Test
    void adjuntoNoSobrescribeResumenConVersionAntigua() throws Exception {
        long cid=numero(crearCliente(),"id");
        var entrada=Map.of("cotizacion",Map.of("cliente",Map.of("id",cid)), "pdfAdjunto",true,"subtotal",100,"igv",18,"total",118);
        String creada=texto(mvc.perform(multipart("/api/cotizaciones/pdf-adjunto").file(datos(entrada)))
                .andExpect(status().isCreated()).andReturn());
        long id=JsonPath.<Number>read(creada,"$.id").longValue(),v=JsonPath.<Number>read(creada,"$.version").longValue();
        var actualizada=Map.of("cotizacion",Map.of("cliente",Map.of("id",cid),"version",v), "pdfAdjunto",true,"subtotal",200,"igv",36,"total",236);
        mvc.perform(multipart(HttpMethod.PUT,"/api/cotizaciones/{id}/pdf-adjunto",id).file(datos(actualizada))).andExpect(status().isOk());
        mvc.perform(multipart(HttpMethod.PUT,"/api/cotizaciones/{id}/pdf-adjunto",id).file(datos(entrada)))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart(HttpMethod.PUT,"/api/cotizaciones/{id}/pdf-adjunto",id).file(datos(actualizada)))
                .andExpect(status().isConflict());
        assertThat(((Number)leer("/api/cotizaciones/"+id).get("total")).intValue()).isEqualTo(236);
    }

    private MockMultipartFile datos(Object entrada) {return new MockMultipartFile("datos","","application/json",json.writeValueAsBytes(entrada));}
    private Map<String,Object> crearCliente() throws Exception {return crear("/api/clientes",Map.of("razonSocial","Cliente","nombreContacto","Contacto original","direccion","Inicial"));}
    private Map<String,Object> crear(String ruta,Object datos) throws Exception {
        return json.readValue(texto(mvc.perform(post(ruta).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(datos)))
                .andExpect(status().isCreated()).andReturn()),new tools.jackson.core.type.TypeReference<>(){});
    }
    private Map<String,Object> leer(String ruta) throws Exception {
        return json.readValue(texto(mvc.perform(get(ruta)).andExpect(status().isOk()).andReturn()),new tools.jackson.core.type.TypeReference<>(){});
    }
    private MvcResult guardar(String ruta,Object datos,int estado) throws Exception {
        return mvc.perform(put(ruta).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(datos))).andExpect(status().is(estado)).andReturn();
    }
    private static String texto(MvcResult r) throws Exception {return r.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);}
    private static long numero(Map<String,Object> datos,String campo) {return ((Number)datos.get(campo)).longValue();}
}

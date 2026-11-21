package com.gestioncomercial.backend;

import com.jayway.jsonpath.JsonPath;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:auth_http_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.session.jdbc.initialize-schema=always",
        "app.auth.enabled=true",
        "APP_ADMIN_PASSWORD=Temporal-admin-123"
})
@ActiveProfiles("test")
class AuthHttpIntegrationTests {
    @Value("${local.server.port}") int port;
    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void protegeElFlujoComercialDesdeElLoginHastaElPdf() throws Exception {
        var admin = new Navegador();
        var comercial = new Navegador();
        admin.enviar("GET", "/api/clientes", null, 401);
        admin.enviar("POST", "/api/auth/login",
                "{\"username\":\"admin\",\"password\":\"Temporal-admin-123\"}", 403);
        admin.login("admin", "Temporal-admin-123");
        assertThat(admin.cookies).containsKey("COMERCIAL_APP_SESSION");
        admin.enviar("GET", "/api/clientes", null, 403);
        admin.cambiar("Temporal-admin-123", "Definitiva-admin-123");
        admin.enviar("GET", "/api/auth/me", null, 401);
        admin.login("admin", "Definitiva-admin-123");
        long cuenta = id(admin.enviar("POST", "/api/usuarios", """
                {"username":"vendedor","nombreCompleto":"Vendedor","rol":"COMERCIAL","claveTemporal":"Temporal-venta-123"}
                """, 201));
        long servicio = id(admin.enviar("POST", "/api/servicios",
                "{\"nombre\":\"Servicio autenticado\",\"precioReferencial\":100}", 201));
        long servicioAlquiler = id(admin.enviar("POST", "/api/servicios", """
                {"nombre":"Medidor de gases","precioReferencial":100,"tipo":"ALQUILER"}
                """, 201));
        byte[] actualizadoAlquiler = admin.enviar("PUT", "/api/servicios/" + servicioAlquiler,
                "{\"nombre\":\"Medidor de gases\",\"precioReferencial\":100}", 200);
        assertThat(JsonPath.<String>read(json(actualizadoAlquiler), "$.tipo")).isEqualTo("ALQUILER");
        new Navegador().enviar("GET", "/api/cotizaciones/seguimiento", null, 401);

        comercial.login("vendedor", "Temporal-venta-123");
        comercial.cambiar("Temporal-venta-123", "Definitiva-venta-123");
        comercial.login("vendedor", "Definitiva-venta-123");
        comercial.enviar("GET", "/api/usuarios", null, 403);
        comercial.enviar("POST", "/api/servicios", "{\"nombre\":\"Prueba\"}", 403);
        comercial.enviar("GET", "/api/servicios/" + servicio, null, 200);
        comercial.enviar("POST", "/api/plantillas-alcance", "{}", 403);
        admin.enviar("POST", "/api/plantillas-alcance", "{}", 400);
        String datosPlantilla = """
                {"nombre":"Alquiler frecuente","texto":"Alcance visible en PDF","servicios":[%d],"productos":[]}
                """.formatted(servicio);
        long plantilla = id(admin.enviar("POST", "/api/plantillas-alcance", datosPlantilla, 201));
        byte[] plantillas = comercial.enviar("GET", "/api/plantillas-alcance", null, 200);
        assertThat(JsonPath.<Number>read(json(plantillas), "$[0].servicios[0]").longValue()).isEqualTo(servicio);
        String alcance = JsonPath.read(json(plantillas), "$[0].texto");
        long cliente = id(comercial.enviar("POST", "/api/clientes", """
                {"razonSocial":"Cliente autenticado","nombreComercial":"Mediciones Andinas","nombreContacto":"Contacto original","direccion":"San Borja"}
                """, 201));
        String coincidencias = json(comercial.enviar("GET", "/api/clientes/buscar?texto=mediciones", null, 200));
        assertThat(JsonPath.<String>read(coincidencias, "$.contenido[0].nombreComercial")).isEqualTo("Mediciones Andinas");
        byte[] cotizacion = comercial.enviar("POST", "/api/cotizaciones",
                "{\"cliente\":{\"id\":" + cliente + "},\"alcanceServicio\":\"" + alcance + "\"}", 201);
        admin.enviar("PUT", "/api/plantillas-alcance/" + plantilla,
                datosPlantilla.replace(alcance, "Versión nueva de la plantilla"), 200);
        admin.enviar("DELETE", "/api/plantillas-alcance/" + plantilla, null, 204);
        assertThat(json(comercial.enviar("GET", "/api/plantillas-alcance", null, 200))).isEqualTo("[]");
        String codigo = JsonPath.read(json(cotizacion), "$.codigo");
        assertThat(codigo).isEqualTo("COT-00001");
        assertThat(JsonPath.<Number>read(json(cotizacion), "$.cliente.id").longValue()).isEqualTo(cliente);
        String seguimiento = "/api/cotizaciones/" + id(cotizacion) + "/seguimiento";
        String bandeja = "/api/cotizaciones/seguimiento";
        String apertura = """
                {"fecha":"2090-05-08","accion":"Confirmar revisión","responsableId":%d}
                """.formatted(cuenta);
        comercial.enviar("POST", seguimiento, apertura, 400);
        comercial.enviar("POST", "/api/detalles-cotizacion", """
                {"cotizacion":{"id":%d},"servicio":{"id":%d},"descripcion":"Medidor",
                 "cantidad":1,"precioUnitario":100}
                """.formatted(id(cotizacion), servicioAlquiler), 400);
        String alquiler = """
                {"cotizacion":{"id":%d},"servicio":{"id":%d},"descripcion":"Alquiler autenticado",
                 "cantidadEquipos":2,"diasAlquiler":2,"precioUnitario":100,"tipoDescuento":"NINGUNO"}
                """.formatted(id(cotizacion), servicioAlquiler);
        comercial.enviar("POST", "/api/detalles-cotizacion", alquiler.replace(",\"diasAlquiler\":2", ""), 400);
        comercial.enviar("POST", "/api/detalles-cotizacion", alquiler.replace("\"diasAlquiler\":2", "\"diasAlquiler\":1.5"), 400);
        byte[] detalle = comercial.enviar("POST", "/api/detalles-cotizacion", alquiler, 201);
        assertThat(JsonPath.<Number>read(json(detalle), "$.cantidad").intValue()).isEqualTo(4);
        assertThat(JsonPath.<Number>read(json(detalle), "$.subtotal").intValue()).isEqualTo(400);
        byte[] actualizado = comercial.enviar("PUT", "/api/detalles-cotizacion/" + id(detalle),
                alquiler.replace("\"diasAlquiler\":2", "\"diasAlquiler\":3"), 200);
        assertThat(JsonPath.<Number>read(json(actualizado), "$.subtotal").intValue()).isEqualTo(600);
        comercial.enviar("PUT", "/api/detalles-cotizacion/" + id(detalle), alquiler, 200);
        String alquilerIndividual = alquiler.replace("Alquiler autenticado", "Alquiler individual")
                .replace("\"cantidadEquipos\":2", "\"cantidadEquipos\":1")
                .replace("\"diasAlquiler\":2", "\"diasAlquiler\":3");
        byte[] individual = comercial.enviar("POST", "/api/detalles-cotizacion", alquilerIndividual, 201);
        assertThat(JsonPath.<Number>read(json(individual), "$.subtotal").intValue()).isEqualTo(300);
        comercial.enviar("PATCH", "/api/cotizaciones/" + id(cotizacion) + "/estado", "\"ENVIADA\"", 200);
        String descargaPdf = "/api/cotizaciones/" + codigo + "/pdf";
        byte[] pdfOficial = comercial.enviar("GET", descargaPdf, null, 200);
        comercial.enviar("PUT", "/api/clientes/" + cliente, """
                {"razonSocial":"Cliente actualizado","nombreContacto":"Contacto actualizado","direccion":"Surco"}
                """, 200);
        assertThat(JsonPath.<java.util.List<?>>read(json(comercial.enviar("GET", bandeja, null, 200)),
                "$.pendientes")).isEmpty();
        comercial.enviar("GET", bandeja + "/responsables", null, 200);
        comercial.enviar("POST", seguimiento, apertura, 204);
        comercial.enviar("POST", seguimiento, apertura, 409);
        String pendiente = json(admin.enviar("GET", bandeja, null, 200));
        long gestion = JsonPath.<Number>read(pendiente, "$.pendientes[0].gestion.id").longValue();
        assertThat(JsonPath.<String>read(pendiente, "$.pendientes[0].codigo")).isEqualTo(codigo);
        assertThat(JsonPath.<String>read(pendiente, "$.pendientes[0].gestion.responsable")).isEqualTo("Vendedor");
        comercial.enviar("POST", seguimiento, """
                {"ultimoId":%d,"fecha":"2090-05-10","accion":"Pedir decisión","nota":"El cliente responderá el viernes"}
                """.formatted(gestion), 204);
        String reprogramada = json(comercial.enviar("GET", bandeja, null, 200));
        assertThat(JsonPath.<String>read(reprogramada, "$.pendientes[0].gestion.fecha")).isEqualTo("2090-05-10");
        long ultima = JsonPath.<Number>read(reprogramada, "$.pendientes[0].gestion.id").longValue();
        comercial.enviar("POST", seguimiento + "/cerrar", """
                {"ultimoId":%d,"nota":"Retomar si nos escribe"}
                """.formatted(ultima), 204);
        String historial = json(comercial.enviar("GET", seguimiento, null, 200));
        assertThat(JsonPath.<java.util.List<String>>read(historial, "$[*].tipo"))
                .containsExactly("CIERRE", "GESTION", "APERTURA");
        assertThat(JsonPath.<String>read(historial, "$[1].nota")).isEqualTo("El cliente responderá el viernes");
        comercial.enviar("POST", seguimiento, """
                {"ultimoId":%d,"fecha":"2090-05-11","accion":"Confirmar pedido"}
                """.formatted(JsonPath.<Number>read(historial, "$[0].id").longValue()), 204);
        comercial.enviar("PATCH", "/api/cotizaciones/" + id(cotizacion) + "/comentario-interno",
                "{\"comentarioInterno\":\"Seguimiento reservado 1842\"}", 200);
        byte[] consulta = admin.enviar("GET", "/api/cotizaciones/" + id(cotizacion), null, 200);
        assertThat(JsonPath.<String>read(json(consulta), "$.comentarioInterno")).isEqualTo("Seguimiento reservado 1842");
        assertThat(JsonPath.<String>read(json(consulta), "$.estado")).isEqualTo("ENVIADA");
        admin.enviar("DELETE", "/api/clientes/" + cliente, null, 400);
        assertThat(JsonPath.<String>read(json(consulta), "$.cliente.direccion")).isEqualTo("San Borja");
        assertThat(JsonPath.<Boolean>read(json(consulta), "$.emisionArchivada")).isTrue();
        try (var pdf = PDDocument.load(pdfOficial)) {
            String contenido = new PDFTextStripper().getText(pdf).replaceAll("\\s+", " ");
            assertThat(contenido).contains("Cliente autenticado", "Contacto original", "San Borja", "Alcance visible en PDF", "S/ 400.00")
                    .contains("Alquiler autenticado Alquiler por 2 días 2.00 S/ 100.00 S/ 0.00 S/ 400.00",
                            "Alquiler individual Alquiler por 3 días 3.00 S/ 100.00 S/ 0.00 S/ 300.00")
                    .doesNotContain("/ equipo / día")
                    .doesNotContain("Seguimiento reservado 1842", "Confirmar pedido");
        }
        comercial.enviar("PATCH", "/api/cotizaciones/" + id(cotizacion) + "/estado", "\"ACEPTADA\"", 200);
        assertThat(comercial.enviar("GET", descargaPdf, null, 200)).isEqualTo(pdfOficial);
        assertThat(JsonPath.<java.util.List<?>>read(json(comercial.enviar("GET", bandeja, null, 200)),
                "$.pendientes")).isEmpty();
        String cerrado = json(comercial.enviar("GET", seguimiento, null, 200));
        assertThat(JsonPath.<String>read(cerrado, "$[0].nota")).contains("aceptada");
        comercial.enviar("GET", "/api/ordenes-trabajo", null, 403);
        admin.enviar("POST", "/api/ordenes-trabajo/cotizacion/" + id(cotizacion), null, 403);
        compruebaAlquilerDeEquipos(admin, comercial, id(cotizacion), id(detalle), id(individual));
        compruebaContactosYDirecciones(admin, comercial);

        comercial.enviar("GET", "/api/oportunidades", null, 403);
        var segundaSesion = new Navegador();
        segundaSesion.login("vendedor", "Definitiva-venta-123");
        comercial.enviar("POST", "/api/auth/logout", null, 204);
        comercial.enviar("GET", "/api/auth/me", null, 401);
        segundaSesion.enviar("GET", "/api/auth/me", null, 200);
        comercial.login("vendedor", "Definitiva-venta-123");
        comercial.enviar("POST", "/api/auth/logout-todas", null, 204);
        segundaSesion.enviar("GET", "/api/auth/me", null, 401);

        comercial.login("vendedor", "Definitiva-venta-123");
        admin.enviar("PUT", "/api/usuarios/" + cuenta,
                "{\"nombreCompleto\":\"Vendedor\",\"rol\":\"COMERCIAL\",\"activo\":false}", 200);
        comercial.enviar("GET", "/api/auth/me", null, 401);
    }

    private void compruebaContactosYDirecciones(Navegador admin, Navegador comercial) throws Exception {
        String datos = """
                {"razonSocial":"Empresa con sedes","nombreContacto":"Contacto de oficina","direccion":"Oficina San Borja",
                 "opciones":{"contactos":[{"nombre":"Compras","telefono":"911222333","telefonoAlternativo":"999888777",
                 "correo":"compras@example.com","predeterminada":true}],
                 "direcciones":[{"nombre":"Planta","direccion":"Planta Lurin","predeterminada":true}]}}
                """;
        long empresa = id(comercial.enviar("POST", "/api/clientes", datos, 201));
        String ficha = "/api/clientes/" + empresa;
        String opciones = json(comercial.enviar("GET", ficha + "/opciones", null, 200));
        long contacto = JsonPath.<Number>read(opciones, "$.contactos[0].id").longValue();
        long direccion = JsonPath.<Number>read(opciones, "$.direcciones[0].id").longValue();
        assertThat(JsonPath.<String>read(opciones, "$.contactos[0].telefonoAlternativo")).isEqualTo("999888777");
        byte[] cotizada = comercial.enviar("POST", "/api/cotizaciones",
                "{\"cliente\":{\"id\":" + empresa + "}}", 201);
        assertThat(JsonPath.<String>read(json(cotizada), "$.cliente.direccion")).isEqualTo("Planta Lurin");
        assertThat(JsonPath.<Number>read(json(cotizada), "$.contactoId").longValue()).isEqualTo(contacto);
        long otra = id(comercial.enviar("POST", "/api/clientes",
                "{\"razonSocial\":\"Otra empresa\",\"nombreContacto\":\"Recepción\"}", 201));
        comercial.enviar("POST", "/api/cotizaciones",
                "{\"cliente\":{\"id\":" + otra + "},\"direccionId\":" + direccion + "}", 400);
        byte[] oficina = comercial.enviar("POST", "/api/cotizaciones",
                "{\"cliente\":{\"id\":" + empresa + "},\"direccionId\":0,\"contactoId\":0}", 201);
        assertThat(JsonPath.<String>read(json(oficina), "$.cliente.direccion")).isEqualTo("Oficina San Borja");
        assertThat(JsonPath.<String>read(json(oficina), "$.cliente.nombreContacto")).isEqualTo("Contacto de oficina");
        long servicio = id(admin.enviar("POST", "/api/servicios",
                "{\"nombre\":\"Servicio en planta\",\"precioReferencial\":100}", 201));
        long cotizacion = id(cotizada);
        comercial.enviar("POST", "/api/detalles-cotizacion", """
                {"cotizacion":{"id":%d},"servicio":{"id":%d},"descripcion":"Servicio en planta",
                 "cantidad":1,"precioUnitario":100}
                """.formatted(cotizacion, servicio), 201);
        String ruta = "/api/cotizaciones/" + cotizacion;
        comercial.enviar("PATCH", ruta + "/estado", "\"ENVIADA\"", 200);
        comercial.enviar("PUT", ficha, """
                {"razonSocial":"Empresa con sedes","nombreContacto":"Nuevo contacto","direccion":"Surco",
                 "opciones":{"contactos":[],"direcciones":[]}}
                """, 200);
        comercial.enviar("PATCH", ruta + "/estado", "\"ACEPTADA\"", 200);
        var historica = comercial.enviar("GET", ruta, null, 200);
        assertThat(JsonPath.<String>read(json(historica), "$.cliente.direccion")).isEqualTo("Planta Lurin");
        assertThat(JsonPath.<String>read(json(historica), "$.cliente.nombreContacto")).isEqualTo("Compras");
        String codigo = JsonPath.read(json(cotizada), "$.codigo");
        try (var pdf = PDDocument.load(comercial.enviar("GET", "/api/cotizaciones/" + codigo + "/pdf", null, 200))) {
            assertThat(new PDFTextStripper().getText(pdf)).contains("Planta Lurin", "Compras", "911222333")
                    .doesNotContain("Surco", "Nuevo contacto");
        }
    }

    private void compruebaAlquilerDeEquipos(Navegador admin, Navegador comercial, long cotizacion,
                                           long detalle, long otroDetalle) throws Exception {
        String ruta = "/api/alquileres";
        String ficha = """
                {"codigo":"%s","nombre":"Medidor","serie":"%s","apto":true}
                """;
        comercial.enviar("POST", ruta + "/equipos", ficha.formatted("MG-01", "Serie A"), 403);
        long equipo = id(admin.enviar("POST", ruta + "/equipos", ficha.formatted("MG-01", "Serie A"), 200));
        long segundo = id(admin.enviar("POST", ruta + "/equipos", ficha.formatted("MG-02", "Serie B"), 200));
        var hoy = java.time.LocalDate.now(java.time.ZoneId.of("America/Lima"));
        String lunes = hoy + "T00:00";
        String miercoles = hoy.plusDays(2) + "T10:00";
        String viernes = hoy.plusDays(4) + "T15:00";
        String domingo = hoy.plusDays(6) + "T10:00";
        String plan = """
                {"detalleId":%d,"equipos":[%s],"entregaPrevista":"%s","devolucionPrevista":"%s"}
                """;
        String posterior = json(comercial.enviar("POST", ruta,
                plan.formatted(otroDetalle, equipo, viernes, domingo), 200));
        long alquilerPosterior = JsonPath.<Number>read(posterior, "$[0].id").longValue();
        String inventario = json(comercial.enviar("GET", ruta + "/equipos", null, 200));
        assertThat(JsonPath.<String>read(inventario, "$[0].estado")).isEqualTo("DISPONIBLE");
        assertThat(JsonPath.<String>read(inventario, "$[0].proximaEntrega")).startsWith(viernes);
        String items = json(comercial.enviar("GET", ruta + "/cotizacion/" + cotizacion, null, 200));
        assertThat(JsonPath.<Number>read(items, "$[1].asignadas").intValue()).isEqualTo(1);
        String disponibilidad = ruta + "/disponibles?detalleId=" + detalle + "&entregaPrevista=";
        String candidatos = json(comercial.enviar("GET", disponibilidad + lunes + "&devolucionPrevista=" + miercoles, null, 200));
        assertThat(JsonPath.<java.util.List<String>>read(candidatos, "$[*].codigo")).containsExactly("MG-01", "MG-02");
        candidatos = json(comercial.enviar("GET", disponibilidad + miercoles + "&devolucionPrevista=" + domingo, null, 200));
        assertThat(JsonPath.<java.util.List<String>>read(candidatos, "$[*].codigo")).containsExactly("MG-02");
        comercial.enviar("POST", ruta, plan.formatted(detalle, segundo + "," + equipo, miercoles, domingo), 400);
        String anterior = json(comercial.enviar("POST", ruta,
                plan.formatted(detalle, equipo + "," + segundo, lunes, miercoles), 200));
        assertThat(JsonPath.<String>read(anterior, "$[0].contacto")).isEqualTo("Contacto original");
        long alquiler = JsonPath.<Number>read(anterior, "$[0].id").longValue();
        long alquilerSegundo = JsonPath.<Number>read(anterior, "$[1].id").longValue();
        comercial.enviar("POST", ruta, plan.formatted(detalle, segundo, viernes, domingo), 400);
        String entrega = "{\"recibidoPor\":\"Encargado\"}";
        var realizada = comercial.enviar("POST", ruta + "/" + alquiler + "/entrega", entrega, 200);
        assertThat(JsonPath.<Boolean>read(json(realizada), "$.equipoAlquilado")).isTrue();
        comercial.enviar("POST", ruta + "/" + alquilerSegundo + "/entrega", entrega, 200);
        String futuras = json(comercial.enviar("GET", ruta + "?estado=PROGRAMADA", null, 200));
        assertThat(JsonPath.<Number>read(futuras, "$.contenido[0].id").longValue()).isEqualTo(alquilerPosterior);
        assertThat(JsonPath.<Boolean>read(futuras, "$.contenido[0].equipoAlquilado")).isTrue();
        comercial.enviar("POST", ruta + "/" + alquilerPosterior + "/entrega", entrega, 400);
        var recepcion = comercial.enviar("POST", ruta + "/" + alquiler + "/devolucion", "{\"apto\":true}", 200);
        assertThat(JsonPath.<Boolean>read(json(recepcion), "$.equipoAlquilado")).isFalse();
        futuras = json(comercial.enviar("GET", ruta + "?estado=PROGRAMADA", null, 200));
        assertThat(JsonPath.<Boolean>read(futuras, "$.contenido[0].equipoAlquilado")).isFalse();
        comercial.enviar("POST", ruta + "/" + alquilerSegundo + "/devolucion",
                "{\"apto\":false,\"observacion\":\"Daño en pantalla\"}", 200);
        String resultado = json(comercial.enviar("GET", ruta + "/equipos", null, 200));
        assertThat(JsonPath.<String>read(resultado, "$[0].estado")).isEqualTo("DISPONIBLE");
        assertThat(JsonPath.<Boolean>read(resultado, "$[0].apto")).isTrue();
        assertThat(JsonPath.<Boolean>read(resultado, "$[1].apto")).isFalse();
        comercial.enviar("PUT", ruta + "/" + alquilerPosterior + "/programacion", """
                {"equipoId":%d,"entregaPrevista":"%s","devolucionPrevista":"%s"}
                """.formatted(segundo, viernes, domingo), 400);
        comercial.enviar("POST", ruta + "/" + alquilerPosterior + "/entrega", entrega, 200);
        var devuelto = comercial.enviar("POST", ruta + "/" + alquilerPosterior + "/devolucion", "{\"apto\":true}", 200);
        assertThat(JsonPath.<String>read(json(devuelto), "$.estado")).isEqualTo("DEVUELTA");
        String historial = json(comercial.enviar("GET", ruta + "?estado=DEVUELTA", null, 200));
        assertThat(JsonPath.<Number>read(historial, "$.totalElementos").intValue()).isEqualTo(3);
    }

    private static long id(byte[] body) {
        return JsonPath.<Number>read(json(body), "$.id").longValue();
    }

    private static String json(byte[] body) {
        return new String(body, StandardCharsets.UTF_8);
    }

    private class Navegador {
        private final Map<String, String> cookies = new LinkedHashMap<>();

        void login(String usuario, String clave) throws Exception {
            enviar("GET", "/api/auth/csrf", null, 200);
            enviar("POST", "/api/auth/login",
                    "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(usuario, clave), 200);
            enviar("GET", "/api/auth/csrf", null, 200);
        }

        void cambiar(String actual, String nueva) throws Exception {
            enviar("POST", "/api/auth/cambiar-clave",
                    "{\"passwordActual\":\"%s\",\"passwordNueva\":\"%s\"}".formatted(actual, nueva), 204);
        }

        byte[] enviar(String metodo, String ruta, String datos, int estado) throws Exception {
            if ((metodo.equals("PUT") && ruta.matches("/api/(clientes|cotizaciones)/[0-9]+"))
                    || (metodo.equals("PATCH") && ruta.endsWith("/comentario-interno"))) {
                String base = ruta.replace("/comentario-interno", "");
                var actual = enviar("GET", base, null, 200);
                var json = tools.jackson.databind.json.JsonMapper.builder().build();
                var entrada = (tools.jackson.databind.node.ObjectNode) json.readTree(datos);
                entrada.put("version", JsonPath.<Number>read(json(actual), "$.version").longValue());
                datos = json.writeValueAsString(entrada);
            }
            var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + ruta))
                    .timeout(Duration.ofSeconds(15));
            if (!cookies.isEmpty()) {
                req.header("Cookie", String.join("; ", cookies.entrySet().stream()
                        .map(cookie -> cookie.getKey() + "=" + cookie.getValue()).toList()));
            }
            String token = cookies.get("XSRF-TOKEN");
            if (token != null && !metodo.equals("GET")) req.header("X-XSRF-TOKEN", token);
            if (datos != null) req.header("Content-Type", "application/json");
            req.method(metodo, datos == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(datos));
            var respuesta = http.send(req.build(), HttpResponse.BodyHandlers.ofByteArray());
            for (String cookie : respuesta.headers().allValues("Set-Cookie")) {
                String[] par = cookie.split(";", 2)[0].split("=", 2);
                if (par[1].isEmpty()) cookies.remove(par[0]);
                else cookies.put(par[0], par[1]);
            }
            assertThat(respuesta.statusCode()).withFailMessage("%s %s: se esperaba %s, se recibió %s: %s",
                    metodo, ruta, estado, respuesta.statusCode(), json(respuesta.body())).isEqualTo(estado);
            return respuesta.body();
        }
    }
}

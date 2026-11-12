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

        comercial.login("vendedor", "Temporal-venta-123");
        comercial.cambiar("Temporal-venta-123", "Definitiva-venta-123");
        comercial.login("vendedor", "Definitiva-venta-123");
        comercial.enviar("GET", "/api/usuarios", null, 403);
        comercial.enviar("POST", "/api/servicios", "{\"nombre\":\"Prueba\"}", 403);
        comercial.enviar("GET", "/api/servicios/" + servicio, null, 200);
        long cliente = id(comercial.enviar("POST", "/api/clientes", """
                {"razonSocial":"Cliente autenticado","nombreContacto":"Contacto"}
                """, 201));
        long oportunidad = id(comercial.enviar("POST", "/api/oportunidades", """
                {"titulo":"Oportunidad autenticada","canalOrigen":"WHATSAPP","cliente":{"id":%d}}
                """.formatted(cliente), 201));
        byte[] cotizacion = comercial.enviar("POST", "/api/cotizaciones",
                "{\"oportunidad\":{\"id\":" + oportunidad + "}}", 201);
        String codigo = JsonPath.read(json(cotizacion), "$.codigo");
        assertThat(codigo).startsWith("COT-");
        comercial.enviar("POST", "/api/detalles-cotizacion", """
                {"cotizacion":{"id":%d},"servicio":{"id":%d},"descripcion":"Servicio autenticado",
                 "cantidad":2,"precioUnitario":100,"tipoDescuento":"NINGUNO","valorDescuento":0}
                """.formatted(id(cotizacion), servicio), 201);
        comercial.enviar("PATCH", "/api/cotizaciones/" + id(cotizacion) + "/estado", "\"ENVIADA\"", 200);
        try (var pdf = PDDocument.load(comercial.enviar("GET", "/api/cotizaciones/" + codigo + "/pdf", null, 200))) {
            assertThat(new PDFTextStripper().getText(pdf)).contains("Cliente autenticado", "Servicio autenticado");
        }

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

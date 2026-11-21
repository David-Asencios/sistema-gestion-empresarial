package com.gestioncomercial.backend;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Peticiones HTTP reales: el contenedor también aplica los límites multipart. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:errores_http_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.servlet.multipart.max-file-size=1KB",
        "spring.servlet.multipart.max-request-size=3KB"
})
@ActiveProfiles("test")
@Import(ErroresHttpIntegrationTests.FalloDeliberado.class)
@ExtendWith(OutputCaptureExtension.class)
class ErroresHttpIntegrationTests {
    @Value("${local.server.port}") int puerto;
    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void parametroObligatorioAusenteEs400() throws Exception {
        var respuesta = enviar("GET", "/api/alquileres/disponibles", null, null);
        comprobarError(respuesta, 400);
    }

    @Test
    void parteMultipartObligatoriaAusenteEs400() throws Exception {
        var respuesta = enviar("POST", "/api/cotizaciones/pdf-adjunto",
                "multipart/form-data; boundary=prueba", multipart(10));
        comprobarError(respuesta, 400);
    }

    @Test
    void jsonInvalidoConserva400() throws Exception {
        comprobarError(enviar("POST", "/api/clientes", "application/json", "{"), 400);
    }

    @Test
    void metodoNoPermitidoConserva405YCabeceraAllow() throws Exception {
        var respuesta = enviar("PUT", "/api/clientes", "application/json", "{}");
        comprobarError(respuesta, 405);
        assertThat(respuesta.headers().firstValue("Allow").orElseThrow()).contains("GET", "POST");
    }

    @Test
    void contenidoNoAdmitidoConserva415() throws Exception {
        var respuesta = enviar("POST", "/api/clientes", "text/plain", "contenido");
        comprobarError(respuesta, 415);
        assertThat(respuesta.headers().firstValue("Accept").orElseThrow()).contains("application/json");
    }

    @Test
    void rutaInexistenteConserva404() throws Exception {
        comprobarError(enviar("GET", "/api/ruta-que-no-existe", null, null), 404);
    }

    @ParameterizedTest
    @ValueSource(ints = {2048, 4096})
    void archivoOSolicitudExcesivaEs413(int bytes) throws Exception {
        var respuesta = enviar("POST", "/api/cotizaciones/pdf-adjunto",
                "multipart/form-data; boundary=prueba", multipart(bytes));
        comprobarError(respuesta, 413);
    }

    @Test
    void errorInternoTieneIdentificadorSinRevelarMensajeNiCausa(CapturedOutput salida) throws Exception {
        var respuesta = enviar("GET", "/api/prueba-error-interno", null, null);
        comprobarError(respuesta, 500);
        String id = JsonPath.read(respuesta.body(), "$.errorId");
        assertThat(UUID.fromString(id).toString()).isEqualTo(id);
        assertThat(respuesta.headers().firstValue("X-Error-Id")).contains(id);
        assertThat(respuesta.body()).doesNotContain("dato-privado-de-prueba", "causa-privada-de-prueba");
        assertThat(salida.getAll()).contains("Error interno id=" + id)
                .doesNotContain("dato-privado-de-prueba", "causa-privada-de-prueba");
    }

    private HttpResponse<String> enviar(String metodo, String ruta, String tipo, String cuerpo) throws Exception {
        var solicitud = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + ruta))
                .timeout(Duration.ofSeconds(15));
        if (tipo != null) solicitud.header("Content-Type", tipo);
        solicitud.method(metodo, cuerpo == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(cuerpo, StandardCharsets.UTF_8));
        return http.send(solicitud.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static String multipart(int bytes) {
        return "--prueba\r\nContent-Disposition: form-data; name=\"archivo\"; filename=\"prueba.pdf\"\r\n"
                + "Content-Type: application/pdf\r\n\r\n" + "a".repeat(bytes) + "\r\n--prueba--\r\n";
    }

    private static void comprobarError(HttpResponse<String> respuesta, int estado) {
        assertThat(respuesta.statusCode()).isEqualTo(estado);
        assertThat(respuesta.headers().firstValue("Content-Type").orElseThrow()).contains("application/json");
        assertThat(JsonPath.<String>read(respuesta.body(), "$.mensaje")).isNotBlank();
    }

    @RestController
    static class FalloDeliberado {
        @GetMapping("/api/prueba-error-interno")
        public String fallar() {
            throw new IllegalStateException("dato-privado-de-prueba",
                    new RuntimeException("causa-privada-de-prueba"));
        }
    }
}

package com.gestioncomercial.backend;

import com.gestioncomercial.backend.service.TextoEnriquecido;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.nio.charset.StandardCharsets;
import static org.assertj.core.api.Assertions.*;

class LimitesTextoTests {
    @ParameterizedTest
    @ValueSource(strings = {"x", "á", "€", "😀"})
    void elLimiteSeMideEnBytesUtf8(String caracter) {
        String limite = caracter.repeat(60000 / caracter.getBytes(StandardCharsets.UTF_8).length);
        assertThat(TextoEnriquecido.normalizar(limite)).isEqualTo(limite);
        assertThatThrownBy(() -> TextoEnriquecido.normalizar(limite + caracter))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void compruebaElTamanoDelHtmlLimpioTambien() {
        String inicio = "<div data-texto-enriquecido=\"true\"><p>";
        String fin = "</p></div>";
        int envoltura = (inicio + fin).getBytes(StandardCharsets.UTF_8).length;
        String limite = inicio + "x".repeat(60000 - envoltura) + fin;
        assertThat(TextoEnriquecido.normalizar(limite).getBytes(StandardCharsets.UTF_8)).hasSize(60000);
        assertThatThrownBy(() -> TextoEnriquecido.normalizar(inicio + "x".repeat(60001 - envoltura) + fin))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

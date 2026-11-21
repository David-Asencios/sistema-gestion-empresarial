package com.gestioncomercial.backend.service;

import com.gestioncomercial.backend.exception.EdicionDesactualizadaException;
import java.util.Objects;

final class VersionEdicion {
    private VersionEdicion() {}

    static void comprobar(Long solicitada, Long actual) {
        if (solicitada == null || solicitada < 0) {
            throw new IllegalArgumentException("Indica la versión del registro que estás editando.");
        }
        if (!Objects.equals(solicitada, actual)) throw new EdicionDesactualizadaException();
    }
}

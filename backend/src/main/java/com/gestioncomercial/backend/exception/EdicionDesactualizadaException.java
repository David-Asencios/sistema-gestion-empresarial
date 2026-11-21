package com.gestioncomercial.backend.exception;

public class EdicionDesactualizadaException extends RuntimeException {
    public EdicionDesactualizadaException() {
        super("Otro usuario modificó el registro. Tus cambios siguen en el formulario; revisa los datos actuales antes de volver a guardarlos.");
    }
}

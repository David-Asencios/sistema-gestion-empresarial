package com.gestioncomercial.backend.exception;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.ErrorResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(EdicionDesactualizadaException.class)
    public ResponseEntity<Map<String, String>> manejarEdicionDesactualizada(EdicionDesactualizadaException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("codigo", "VERSION_DESACTUALIZADA", "mensaje", ex.getMessage()));
    }

    @ExceptionHandler(RecursoEnUsoException.class)
    public ResponseEntity<Map<String, String>> manejarRecursoEnUso(RecursoEnUsoException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("mensaje", ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> manejarParametroInvalido(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.badRequest().body(Map.of(
                "mensaje", "El parámetro " + ex.getName() + " contiene un valor no válido"));
    }

    @ExceptionHandler({ConflictoConcurrenteException.class, ConcurrencyFailureException.class})
    public ResponseEntity<Map<String, String>> manejarConflictoConcurrente(RuntimeException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "mensaje", "Otro proceso modificó o está utilizando la cotización. Actualice los datos y vuelva a intentarlo."));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> manejarJsonInvalido(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest().body(Map.of(
                "mensaje", "El JSON contiene un formato o un valor no válido"));
    }

    @ExceptionHandler(RecursoNoEncontradoException.class)
    public ResponseEntity<Map<String, String>> manejarRecursoNoEncontrado( RecursoNoEncontradoException excepcion) {

        Map<String, String> respuesta = Map.of("mensaje", excepcion.getMessage() );

        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(respuesta);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String , String>> manejarValidaciones(MethodArgumentNotValidException ex){

        Map<String , String > errores = new LinkedHashMap<>();

        for(FieldError error: ex.getBindingResult().getFieldErrors())
            errores.put(error.getField(), error.getDefaultMessage());

        return new ResponseEntity<>(errores,HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(RecursoDuplicadoException.class)
    public ResponseEntity<Map<String, String>> manejarRecursoDuplicado(
            RecursoDuplicadoException excepcion) {

        Map<String, String> respuesta = Map.of("mensaje", excepcion.getMessage());

        return ResponseEntity.status(HttpStatus.CONFLICT).body(respuesta);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> manejarErrorInesperado(Exception excepcion) {
        // Spring MVC ya conoce el estado y las cabeceras de sus errores de entrada.
        // Conservarlos evita convertir una solicitud incompleta en un error interno.
        if (excepcion instanceof ErrorResponse error && error.getStatusCode().is4xxClientError()) {
            return ResponseEntity.status(error.getStatusCode()).headers(error.getHeaders())
                    .body(Map.of("mensaje", mensajeDeEntrada(error.getStatusCode().value())));
        }

        String errorId = UUID.randomUUID().toString();
        // No registrar el mensaje o la causa completa: pueden contener datos de la solicitud o SQL.
        Object origen = excepcion.getStackTrace().length == 0
                ? excepcion.getClass().getName() : excepcion.getStackTrace()[0];
        log.error("Error interno id={} tipo={} origen={} causa={}", errorId,
                excepcion.getClass().getName(), origen,
                excepcion.getCause() == null ? "ninguna" : excepcion.getCause().getClass().getName());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .header("X-Error-Id", errorId)
                .body(Map.of("mensaje", "Ocurrió un error interno en el servidor", "errorId", errorId));
    }

    private static String mensajeDeEntrada(int estado) {
        return switch (estado) {
            case 400 -> "La solicitud está incompleta o contiene datos no válidos";
            case 404 -> "No se encontró el recurso solicitado";
            case 405 -> "El método HTTP no está permitido para esta ruta";
            case 406 -> "El formato de respuesta solicitado no está disponible";
            case 413 -> "El archivo o la solicitud supera el tamaño permitido";
            case 415 -> "El tipo de contenido de la solicitud no está permitido";
            default -> "No se pudo procesar la solicitud";
        };
    }


    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> manejarArgumentoInvalido(
            IllegalArgumentException excepcion) {

        Map<String, String> respuesta = new LinkedHashMap<>();
        respuesta.put("mensaje", excepcion.getMessage());

        return ResponseEntity.badRequest().body(respuesta);
    }


    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> manejarIntegridadDatos(
            DataIntegrityViolationException ex) {

        Map<String, String> respuesta = new HashMap<>();
        respuesta.put(
                "mensaje",
                "No se pudo completar la operación porque existe un dato duplicado o una relación inválida."
        );

        return ResponseEntity.status(HttpStatus.CONFLICT).body(respuesta);
    }


}

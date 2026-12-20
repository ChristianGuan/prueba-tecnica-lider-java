package com.banco.productos.infraestructura.rest;

import java.util.Map;
import java.util.TreeMap;

import com.banco.productos.dominio.excepciones.CodigoRepetidoException;
import com.banco.productos.dominio.excepciones.EventoNoPublicadoException;
import com.banco.productos.dominio.excepciones.ProductoInactivoException;
import com.banco.productos.dominio.excepciones.ProductoNoEncontradoException;
import com.banco.productos.dominio.excepciones.ReglaDeNegocioException;
import com.fasterxml.jackson.databind.JsonMappingException;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** El único lugar que decide qué código HTTP corresponde a cada error. */
@RestControllerAdvice
class ManejadorErrores extends ResponseEntityExceptionHandler {

    // Errores del negocio

    @ExceptionHandler(ProductoNoEncontradoException.class)
    ProblemDetail noEncontrado(ProductoNoEncontradoException e) {
        return problema(HttpStatus.NOT_FOUND, "No encontrado", e.getMessage());
    }

    @ExceptionHandler({CodigoRepetidoException.class, ProductoInactivoException.class})
    ProblemDetail conflicto(RuntimeException e) {
        return problema(HttpStatus.CONFLICT, "Conflicto", e.getMessage());
    }

    @ExceptionHandler(ReglaDeNegocioException.class)
    ProblemDetail reglaIncumplida(ReglaDeNegocioException e) {
        return problema(HttpStatus.UNPROCESSABLE_ENTITY, "Regla de negocio incumplida", e.getMessage());
    }

    // Errores técnicos

    @ExceptionHandler(EventoNoPublicadoException.class)
    ProblemDetail eventoNoPublicado(EventoNoPublicadoException e) {
        logger.error("RabbitMQ no recibió el evento; el producto sigue activo", e);
        return problema(HttpStatus.SERVICE_UNAVAILABLE, "Servicio no disponible", e.getMessage());
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail cambioSimultaneo() {
        return problema(HttpStatus.CONFLICT, "Conflicto",
                "Otra persona cambió el producto al mismo tiempo. Consúltelo e intente de nuevo.");
    }

    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
    ProblemDetail baseDeDatosCaida(Exception e) {
        logger.error("La base de datos no responde", e);
        return problema(HttpStatus.SERVICE_UNAVAILABLE, "Servicio no disponible",
                "No pudimos completar la operación en este momento. Intente de nuevo en unos minutos.");
    }

    /** El detalle va al log y no al cliente, para no mostrar datos internos. */
    @ExceptionHandler(Exception.class)
    ProblemDetail inesperado(Exception e) {
        logger.error("Error inesperado", e);
        return problema(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno", "Ocurrió un error inesperado.");
    }

    // Datos con formato inválido: siempre 400, indicando el campo

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errores = new TreeMap<>();
        e.getFieldErrors().forEach(error -> errores.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return datosInvalidos(errores);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errores = new TreeMap<>();
        e.getParameterValidationResults().forEach(resultado -> errores.put(
                resultado.getMethodParameter().getParameterName(),
                resultado.getResolvableErrors().getFirst().getDefaultMessage()));
        return datosInvalidos(errores);
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return datosInvalidos(Map.of(e.getPropertyName(), "valor no válido: " + e.getValue()));
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (e.getCause() instanceof JsonMappingException causa && !causa.getPath().isEmpty()) {
            return datosInvalidos(Map.of(causa.getPath().getLast().getFieldName(), "valor no válido"));
        }
        return ResponseEntity.badRequest().body(
                problema(HttpStatus.BAD_REQUEST, "Datos inválidos", "El cuerpo no es un JSON válido"));
    }

    private static ResponseEntity<Object> datosInvalidos(Map<String, String> errores) {
        ProblemDetail problema = problema(HttpStatus.BAD_REQUEST, "Datos inválidos",
                "Revise estos campos: " + String.join(", ", errores.keySet()));
        problema.setProperty("errores", errores);
        return ResponseEntity.badRequest().body(problema);
    }

    private static ProblemDetail problema(HttpStatus estado, String titulo, String detalle) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(estado, detalle);
        problema.setTitle(titulo);
        return problema;
    }
}

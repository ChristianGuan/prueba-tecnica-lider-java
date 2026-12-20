package com.banco.solicitudes.infraestructura.rest;

import java.util.Map;
import java.util.TreeMap;

import com.banco.solicitudes.dominio.excepciones.ProductoDesactivadoException;
import com.banco.solicitudes.dominio.excepciones.ProductosNoDisponibleException;
import com.banco.solicitudes.dominio.excepciones.SolicitudNoEncontradaException;
import com.banco.solicitudes.dominio.excepciones.SolicitudNoPendienteException;
import com.banco.solicitudes.dominio.excepciones.SolicitudRepetidaException;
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
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** El único lugar que decide qué código HTTP corresponde a cada error. */
@RestControllerAdvice
class ManejadorErrores extends ResponseEntityExceptionHandler {

    // Errores del negocio

    @ExceptionHandler(SolicitudNoEncontradaException.class)
    ProblemDetail noEncontrada(SolicitudNoEncontradaException e) {
        return problema(HttpStatus.NOT_FOUND, "No encontrada", e.getMessage());
    }

    @ExceptionHandler({SolicitudRepetidaException.class, SolicitudNoPendienteException.class,
            ProductoDesactivadoException.class})
    ProblemDetail conflicto(RuntimeException e) {
        return problema(HttpStatus.CONFLICT, "Conflicto", e.getMessage());
    }

    // Errores técnicos

    @ExceptionHandler(ProductosNoDisponibleException.class)
    ProblemDetail productosNoDisponible(ProductosNoDisponibleException e) {
        logger.warn("No se pudo consultar el microservicio de productos", e);
        return problema(HttpStatus.SERVICE_UNAVAILABLE, "Servicio no disponible", e.getMessage());
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail cambioSimultaneo() {
        return problema(HttpStatus.CONFLICT, "Conflicto",
                "La solicitud cambió al mismo tiempo. Consúltela e intente de nuevo.");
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
    protected ResponseEntity<Object> handleMissingServletRequestParameter(MissingServletRequestParameterException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return datosInvalidos(Map.of(e.getParameterName(), "es obligatorio"));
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

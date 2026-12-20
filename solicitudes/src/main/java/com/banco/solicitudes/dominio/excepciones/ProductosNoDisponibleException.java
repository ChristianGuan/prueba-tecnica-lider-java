package com.banco.solicitudes.dominio.excepciones;

/** No se pudo saber cómo está el producto. No significa que no exista: hay que intentar más tarde. */
public class ProductosNoDisponibleException extends RuntimeException {

    public ProductosNoDisponibleException(Throwable causa) {
        super("No pudimos validar el producto en este momento. Intente de nuevo en unos minutos.", causa);
    }
}

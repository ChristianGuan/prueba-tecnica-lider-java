package com.banco.solicitudes.dominio.excepciones;

/** Se intentó aprobar, pero el producto ya no está activo: la solicitud quedó rechazada. */
public class ProductoDesactivadoException extends RuntimeException {

    public ProductoDesactivadoException(String codigoProducto) {
        super("La solicitud quedó rechazada porque el producto " + codigoProducto + " ya no está activo");
    }
}

package com.banco.solicitudes.dominio.excepciones;

/** Un cliente no puede tener dos solicitudes pendientes del mismo producto. */
public class SolicitudRepetidaException extends RuntimeException {

    public SolicitudRepetidaException(String codigoProducto) {
        super("El cliente ya tiene una solicitud pendiente del producto " + codigoProducto);
    }
}

package com.banco.productos.dominio.excepciones;

/** Los datos incumplen una regla del banco. */
public class ReglaDeNegocioException extends RuntimeException {

    public ReglaDeNegocioException(String mensaje) {
        super(mensaje);
    }
}

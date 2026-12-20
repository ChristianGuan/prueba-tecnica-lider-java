package com.banco.productos.dominio.excepciones;

/** Ya existe un producto con ese código. */
public class CodigoRepetidoException extends RuntimeException {

    public CodigoRepetidoException(String codigo) {
        super("Ya existe un producto con el código " + codigo);
    }
}

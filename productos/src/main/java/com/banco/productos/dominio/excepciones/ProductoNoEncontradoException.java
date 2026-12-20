package com.banco.productos.dominio.excepciones;

/** No hay ningún producto con ese código. */
public class ProductoNoEncontradoException extends RuntimeException {

    public ProductoNoEncontradoException(String codigo) {
        super("No existe un producto con el código " + codigo);
    }
}

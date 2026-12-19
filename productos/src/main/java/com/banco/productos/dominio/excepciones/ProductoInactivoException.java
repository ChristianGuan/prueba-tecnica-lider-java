package com.banco.productos.dominio.excepciones;

/** El estado del producto no permite la operación, aunque los datos sean válidos. */
public class ProductoInactivoException extends RuntimeException {

    public ProductoInactivoException(String codigo) {
        super("El producto " + codigo + " está inactivo y no se puede actualizar");
    }
}

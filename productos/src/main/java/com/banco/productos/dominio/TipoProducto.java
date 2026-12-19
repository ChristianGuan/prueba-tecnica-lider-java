package com.banco.productos.dominio;

public enum TipoProducto {
    CUENTA_AHORROS(true),
    CUENTA_CORRIENTE(false),
    CDT(true),
    TARJETA_CREDITO(false),
    CREDITO_CONSUMO(false);

    private final boolean permiteDolares;

    TipoProducto(boolean permiteDolares) {
        this.permiteDolares = permiteDolares;
    }

    public boolean permiteDolares() {
        return permiteDolares;
    }
}

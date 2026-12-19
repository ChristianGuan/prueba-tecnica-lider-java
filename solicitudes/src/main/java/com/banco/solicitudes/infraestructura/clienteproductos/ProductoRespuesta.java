package com.banco.solicitudes.infraestructura.clienteproductos;

import java.math.BigDecimal;

import com.banco.solicitudes.dominio.Moneda;
import com.banco.solicitudes.dominio.ProductoConsultado;

/** Los campos que se leen de la respuesta de productos. Los demás se ignoran. */
record ProductoRespuesta(String estado, Moneda moneda, BigDecimal montoMinimoApertura) {

    boolean incompleta() {
        return estado == null || moneda == null || montoMinimoApertura == null;
    }

    ProductoConsultado aDominio() {
        return new ProductoConsultado("ACTIVO".equals(estado), moneda, montoMinimoApertura);
    }
}

package com.banco.productos.aplicacion;

import java.math.BigDecimal;

import com.banco.productos.dominio.Moneda;
import com.banco.productos.dominio.TipoProducto;

/** Los datos que se envían tanto al registrar como al actualizar. */
public record DatosProducto(
        String nombre,
        TipoProducto tipo,
        String descripcion,
        BigDecimal tasaInteresAnual,
        BigDecimal montoMinimoApertura,
        Moneda moneda) {
}

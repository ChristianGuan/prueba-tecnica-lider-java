package com.banco.productos.infraestructura.rest;

import java.math.BigDecimal;

import com.banco.productos.aplicacion.DatosProducto;
import com.banco.productos.dominio.Moneda;
import com.banco.productos.dominio.TipoProducto;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Cuerpo de la petición para actualizar. No tiene código ni estado: por aquí no se pueden cambiar. */
record ActualizarProductoPeticion(
        @NotBlank @Size(max = 100) String nombre,
        @NotNull TipoProducto tipo,
        @Size(max = 500) String descripcion,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal tasaInteresAnual,
        @NotNull @DecimalMin("0") @Digits(integer = 17, fraction = 2) BigDecimal montoMinimoApertura,
        @NotNull Moneda moneda) {

    DatosProducto datos() {
        return new DatosProducto(nombre, tipo, descripcion, tasaInteresAnual, montoMinimoApertura, moneda);
    }
}

package com.banco.solicitudes.infraestructura.rest;

import java.math.BigDecimal;

import com.banco.solicitudes.dominio.Moneda;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Cuerpo de la petición para crear una solicitud. */
record CrearSolicitudPeticion(
        @NotBlank @Size(max = 20) String documentoCliente,
        @NotBlank @Size(max = 20) String codigoProducto,
        @NotNull @DecimalMin("0") @Digits(integer = 17, fraction = 2) BigDecimal montoInicial,
        @NotNull Moneda moneda) {
}

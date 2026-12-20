package com.banco.solicitudes.dominio;

import java.math.BigDecimal;

/** Lo único que una solicitud necesita saber del producto. El catálogo completo es de productos. */
public record ProductoConsultado(boolean activo, Moneda moneda, BigDecimal montoMinimoApertura) {
}

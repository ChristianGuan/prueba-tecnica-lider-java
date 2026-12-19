package com.banco.productos.aplicacion.puertos;

import java.math.BigDecimal;

import com.banco.productos.dominio.EstadoProducto;
import com.banco.productos.dominio.TipoProducto;

/** Condiciones del listado. Un valor nulo significa "sin filtrar por este campo". */
public record FiltroProductos(TipoProducto tipo, EstadoProducto estado, BigDecimal tasaMin, BigDecimal tasaMax) {
}

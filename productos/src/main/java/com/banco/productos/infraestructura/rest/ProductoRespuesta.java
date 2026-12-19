package com.banco.productos.infraestructura.rest;

import java.math.BigDecimal;
import java.time.Instant;

import com.banco.productos.dominio.EstadoProducto;
import com.banco.productos.dominio.Moneda;
import com.banco.productos.dominio.Producto;
import com.banco.productos.dominio.TipoProducto;

/** Lo que se devuelve de un producto. Es parte del contrato: lo lee el microservicio de solicitudes. */
record ProductoRespuesta(
        String codigo,
        String nombre,
        TipoProducto tipo,
        String descripcion,
        BigDecimal tasaInteresAnual,
        BigDecimal montoMinimoApertura,
        Moneda moneda,
        EstadoProducto estado,
        Instant creadoEn,
        Instant actualizadoEn) {

    static ProductoRespuesta desde(Producto producto) {
        return new ProductoRespuesta(producto.codigo(), producto.nombre(), producto.tipo(), producto.descripcion(),
                producto.tasaInteresAnual(), producto.montoMinimoApertura(), producto.moneda(), producto.estado(),
                producto.creadoEn(), producto.actualizadoEn());
    }
}

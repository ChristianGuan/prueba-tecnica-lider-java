package com.banco.productos.infraestructura.persistencia;

import java.math.BigDecimal;
import java.time.Instant;

import com.banco.productos.dominio.EstadoProducto;
import com.banco.productos.dominio.Moneda;
import com.banco.productos.dominio.Producto;
import com.banco.productos.dominio.TipoProducto;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Una fila de la tabla productos. No tiene reglas: esas están en {@link Producto}. */
@Entity
@Table(name = "productos")
class ProductoEntidad {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(updatable = false)
    private String codigo;

    private String nombre;

    @Enumerated(EnumType.STRING)
    private TipoProducto tipo;

    private String descripcion;

    private BigDecimal tasaInteresAnual;

    private BigDecimal montoMinimoApertura;

    @Enumerated(EnumType.STRING)
    private Moneda moneda;

    @Enumerated(EnumType.STRING)
    private EstadoProducto estado;

    @Column(updatable = false)
    private Instant creadoEn;

    private Instant actualizadoEn;

    /** Si dos personas cambian la misma fila a la vez, la segunda falla en lugar de pisar a la primera. */
    @Version
    private Long version;

    /** Lo necesita JPA para crear el objeto antes de llenarlo. */
    protected ProductoEntidad() {
    }

    static ProductoEntidad desde(Producto producto) {
        ProductoEntidad entidad = new ProductoEntidad();
        entidad.codigo = producto.codigo();
        entidad.creadoEn = producto.creadoEn();
        entidad.copiarCambios(producto);
        return entidad;
    }

    void copiarCambios(Producto producto) {
        nombre = producto.nombre();
        tipo = producto.tipo();
        descripcion = producto.descripcion();
        tasaInteresAnual = producto.tasaInteresAnual();
        montoMinimoApertura = producto.montoMinimoApertura();
        moneda = producto.moneda();
        estado = producto.estado();
        actualizadoEn = producto.actualizadoEn();
    }

    Producto aDominio() {
        return new Producto(codigo, nombre, tipo, descripcion, tasaInteresAnual, montoMinimoApertura,
                moneda, estado, creadoEn, actualizadoEn);
    }
}

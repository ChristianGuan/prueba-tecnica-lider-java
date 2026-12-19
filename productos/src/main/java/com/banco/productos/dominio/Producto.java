package com.banco.productos.dominio;

import java.math.BigDecimal;
import java.time.Instant;

import com.banco.productos.dominio.excepciones.ProductoInactivoException;
import com.banco.productos.dominio.excepciones.ReglaDeNegocioException;

/**
 * Producto del catálogo. Las reglas se comprueban al construirlo, así que no puede existir
 * un producto inválido. Es inmutable: cada cambio devuelve un producto nuevo.
 */
public record Producto(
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

    private static final BigDecimal TASA_MAXIMA = new BigDecimal("100");

    public Producto {
        exigir(codigo != null && !codigo.isBlank(), "El código es obligatorio");
        exigir(nombre != null && !nombre.isBlank(), "El nombre es obligatorio");
        exigir(nombre.length() <= 100, "El nombre no puede exceder 100 caracteres");
        exigir(tipo != null, "El tipo es obligatorio");
        exigir(moneda != null, "La moneda es obligatoria");
        exigir(estado != null, "El estado es obligatorio");
        exigir(tasaInteresAnual != null
                        && tasaInteresAnual.signum() >= 0
                        && tasaInteresAnual.compareTo(TASA_MAXIMA) <= 0,
                "La tasa de interés anual debe estar entre 0 y 100");
        exigir(montoMinimoApertura != null && montoMinimoApertura.signum() >= 0,
                "El monto mínimo de apertura no puede ser negativo");
        exigir(moneda != Moneda.USD || tipo.permiteDolares(),
                "En USD solo se permiten cuentas de ahorros o CDT");
    }

    public static Producto registrar(String codigo, String nombre, TipoProducto tipo, String descripcion,
                                     BigDecimal tasaInteresAnual, BigDecimal montoMinimoApertura,
                                     Moneda moneda, EstadoProducto estado, Instant ahora) {
        return new Producto(codigo, nombre, tipo, descripcion, tasaInteresAnual, montoMinimoApertura,
                moneda, estado, ahora, ahora);
    }

    /** No recibe el código ni el estado: el código no cambia y el estado tiene su propia operación. */
    public Producto actualizar(String nombre, TipoProducto tipo, String descripcion,
                               BigDecimal tasaInteresAnual, BigDecimal montoMinimoApertura,
                               Moneda moneda, Instant ahora) {
        if (!estaActivo()) {
            throw new ProductoInactivoException(codigo);
        }
        return new Producto(codigo, nombre, tipo, descripcion, tasaInteresAnual, montoMinimoApertura,
                moneda, estado, creadoEn, ahora);
    }

    /** Desactivar un producto ya inactivo no cambia nada. */
    public Producto desactivar(Instant ahora) {
        if (!estaActivo()) {
            return this;
        }
        return new Producto(codigo, nombre, tipo, descripcion, tasaInteresAnual, montoMinimoApertura,
                moneda, EstadoProducto.INACTIVO, creadoEn, ahora);
    }

    public boolean estaActivo() {
        return estado == EstadoProducto.ACTIVO;
    }

    private static void exigir(boolean condicion, String mensaje) {
        if (!condicion) {
            throw new ReglaDeNegocioException(mensaje);
        }
    }
}

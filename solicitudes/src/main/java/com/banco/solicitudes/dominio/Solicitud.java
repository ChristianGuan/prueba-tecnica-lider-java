package com.banco.solicitudes.dominio;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.banco.solicitudes.dominio.excepciones.SolicitudNoPendienteException;

/**
 * Solicitud de un cliente para abrir un producto. Es inmutable: cada cambio devuelve una solicitud nueva.
 * El motivo de rechazo es nulo, salvo en las rechazadas.
 */
public record Solicitud(
        UUID id,
        String documentoCliente,
        String codigoProducto,
        BigDecimal montoInicial,
        Moneda moneda,
        EstadoSolicitud estado,
        String motivoRechazo,
        Instant creadaEn,
        Instant actualizadaEn) {

    public static final String PRODUCTO_DESACTIVADO = "Producto desactivado";

    public Solicitud {
        boolean rechazada = estado == EstadoSolicitud.RECHAZADA;
        boolean tieneMotivo = motivoRechazo != null;
        if (rechazada != tieneMotivo) {
            throw new IllegalArgumentException("Solo una solicitud rechazada lleva motivo, y siempre lo lleva");
        }
    }

    /** Queda pendiente si cumple las condiciones del producto; si no, rechazada con el motivo. */
    public static Solicitud crear(String documentoCliente, String codigoProducto, BigDecimal montoInicial,
                                  Moneda moneda, Optional<ProductoConsultado> consultado, Instant ahora) {
        String motivo = motivoDeRechazo(consultado, montoInicial, moneda);
        EstadoSolicitud estadoInicial = motivo == null ? EstadoSolicitud.PENDIENTE : EstadoSolicitud.RECHAZADA;
        return new Solicitud(UUID.randomUUID(), documentoCliente, codigoProducto, montoInicial, moneda,
                estadoInicial, motivo, ahora, ahora);
    }

    /**
     * Aprueba la solicitud, o la rechaza si el producto se desactivó después de crearla.
     * El monto y la moneda no se revisan otra vez: se mantienen las condiciones aceptadas al crear.
     */
    public Solicitud aprobar(Optional<ProductoConsultado> consultado, Instant ahora) {
        if (estado != EstadoSolicitud.PENDIENTE) {
            throw new SolicitudNoPendienteException(id, estado);
        }
        if (consultado.isEmpty() || !consultado.get().activo()) {
            return cambiarEstado(EstadoSolicitud.RECHAZADA, PRODUCTO_DESACTIVADO, ahora);
        }
        return cambiarEstado(EstadoSolicitud.APROBADA, null, ahora);
    }

    /** Devuelve el primer motivo que encuentra, o nulo si cumple todo. El orden importa. */
    private static String motivoDeRechazo(Optional<ProductoConsultado> consultado, BigDecimal monto, Moneda moneda) {
        if (consultado.isEmpty()) {
            return "El producto no existe";
        }
        ProductoConsultado producto = consultado.get();
        if (!producto.activo()) {
            return "El producto está inactivo";
        }
        if (producto.moneda() != moneda) {
            return "La moneda no coincide con la del producto";
        }
        if (monto.compareTo(producto.montoMinimoApertura()) < 0) {
            return "El monto inicial no cubre el monto mínimo de apertura";
        }
        return null;
    }

    private Solicitud cambiarEstado(EstadoSolicitud nuevo, String motivo, Instant ahora) {
        return new Solicitud(id, documentoCliente, codigoProducto, montoInicial, moneda,
                nuevo, motivo, creadaEn, ahora);
    }
}

package com.banco.solicitudes.infraestructura.rest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.banco.solicitudes.dominio.EstadoSolicitud;
import com.banco.solicitudes.dominio.Moneda;
import com.banco.solicitudes.dominio.Solicitud;

/** Lo que se devuelve de una solicitud. El motivo es nulo, salvo en las rechazadas. */
record SolicitudRespuesta(
        UUID id,
        String documentoCliente,
        String codigoProducto,
        BigDecimal montoInicial,
        Moneda moneda,
        EstadoSolicitud estado,
        String motivoRechazo,
        Instant creadaEn,
        Instant actualizadaEn) {

    static SolicitudRespuesta desde(Solicitud solicitud) {
        return new SolicitudRespuesta(solicitud.id(), solicitud.documentoCliente(), solicitud.codigoProducto(),
                solicitud.montoInicial(), solicitud.moneda(), solicitud.estado(), solicitud.motivoRechazo(),
                solicitud.creadaEn(), solicitud.actualizadaEn());
    }
}

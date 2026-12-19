package com.banco.solicitudes.dominio;

import java.util.UUID;

/** Solo se aprueba una solicitud pendiente: las aprobadas y las rechazadas ya no cambian. */
public class SolicitudNoPendienteException extends RuntimeException {

    public SolicitudNoPendienteException(UUID id, EstadoSolicitud estado) {
        super("La solicitud " + id + " no se puede aprobar porque está " + estado);
    }
}

package com.banco.solicitudes.dominio.excepciones;

import java.util.UUID;

public class SolicitudNoEncontradaException extends RuntimeException {

    public SolicitudNoEncontradaException(UUID id) {
        super("No existe una solicitud con el identificador " + id);
    }
}

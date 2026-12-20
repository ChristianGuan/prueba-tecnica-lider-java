package com.banco.solicitudes.infraestructura.persistencia;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.banco.solicitudes.aplicacion.puertos.RepositorioSolicitudes;
import com.banco.solicitudes.dominio.EstadoSolicitud;
import com.banco.solicitudes.dominio.Solicitud;
import com.banco.solicitudes.dominio.excepciones.SolicitudNoPendienteException;
import com.banco.solicitudes.dominio.excepciones.SolicitudRepetidaException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Adaptador: cumple el puerto {@link RepositorioSolicitudes} usando PostgreSQL. */
@Repository
class RepositorioSolicitudesJpa implements RepositorioSolicitudes {

    private static final String UNA_PENDIENTE = "uk_solicitudes_pendiente";

    private final SolicitudJpaRepository jpa;

    RepositorioSolicitudesJpa(SolicitudJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Solicitud registrar(Solicitud solicitud) {
        try {
            return jpa.saveAndFlush(SolicitudEntidad.desde(solicitud)).aDominio();
        } catch (DataIntegrityViolationException e) {
            if (e.getCause() instanceof ConstraintViolationException causa
                    && UNA_PENDIENTE.equals(causa.getConstraintName())) {
                throw new SolicitudRepetidaException(solicitud.codigoProducto());
            }
            throw e;
        }
    }

    /** Lee y guarda en la misma transacción: si alguien la cambia en medio, la versión lo detecta. */
    @Override
    @Transactional
    public Solicitud actualizar(Solicitud solicitud) {
        SolicitudEntidad entidad = jpa.findById(solicitud.id()).orElseThrow();
        if (entidad.estado() != EstadoSolicitud.PENDIENTE) {
            throw new SolicitudNoPendienteException(solicitud.id(), entidad.estado());
        }
        entidad.copiarCambios(solicitud);
        return jpa.saveAndFlush(entidad).aDominio();
    }

    @Override
    @Transactional
    public int rechazarPendientes(String codigoProducto, String motivo, Instant ahora) {
        return jpa.rechazarPendientes(codigoProducto, motivo, ahora);
    }

    @Override
    public Optional<Solicitud> buscarPorId(UUID id) {
        return jpa.findById(id).map(SolicitudEntidad::aDominio);
    }

    @Override
    public boolean existePendiente(String documentoCliente, String codigoProducto) {
        return jpa.existsByDocumentoClienteAndCodigoProductoAndEstado(
                documentoCliente, codigoProducto, EstadoSolicitud.PENDIENTE);
    }

    @Override
    public List<Solicitud> listarPorCliente(String documentoCliente) {
        return jpa.findByDocumentoClienteOrderByCreadaEnDesc(documentoCliente).stream()
                .map(SolicitudEntidad::aDominio)
                .toList();
    }
}

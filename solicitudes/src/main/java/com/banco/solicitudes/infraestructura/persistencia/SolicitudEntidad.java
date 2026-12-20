package com.banco.solicitudes.infraestructura.persistencia;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.banco.solicitudes.dominio.EstadoSolicitud;
import com.banco.solicitudes.dominio.Moneda;
import com.banco.solicitudes.dominio.Solicitud;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Una fila de la tabla solicitudes. No tiene reglas: esas están en {@link Solicitud}. */
@Entity
@Table(name = "solicitudes")
class SolicitudEntidad {

    @Id
    private UUID id;

    @Column(updatable = false)
    private String documentoCliente;

    @Column(updatable = false)
    private String codigoProducto;

    @Column(updatable = false)
    private BigDecimal montoInicial;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private Moneda moneda;

    @Enumerated(EnumType.STRING)
    private EstadoSolicitud estado;

    private String motivoRechazo;

    @Column(updatable = false)
    private Instant creadaEn;

    private Instant actualizadaEn;

    /** Si un asesor y el evento cambian la misma fila a la vez, el segundo falla en lugar de pisar al primero. */
    @Version
    private Long version;

    /** Lo necesita JPA para crear el objeto antes de llenarlo. */
    protected SolicitudEntidad() {
    }

    static SolicitudEntidad desde(Solicitud solicitud) {
        SolicitudEntidad entidad = new SolicitudEntidad();
        entidad.id = solicitud.id();
        entidad.documentoCliente = solicitud.documentoCliente();
        entidad.codigoProducto = solicitud.codigoProducto();
        entidad.montoInicial = solicitud.montoInicial();
        entidad.moneda = solicitud.moneda();
        entidad.creadaEn = solicitud.creadaEn();
        entidad.copiarCambios(solicitud);
        return entidad;
    }

    /** Lo único que cambia después de crearla. */
    void copiarCambios(Solicitud solicitud) {
        estado = solicitud.estado();
        motivoRechazo = solicitud.motivoRechazo();
        actualizadaEn = solicitud.actualizadaEn();
    }

    EstadoSolicitud estado() {
        return estado;
    }

    Solicitud aDominio() {
        return new Solicitud(id, documentoCliente, codigoProducto, montoInicial, moneda,
                estado, motivoRechazo, creadaEn, actualizadaEn);
    }
}

package com.banco.solicitudes.infraestructura.persistencia;

import java.util.List;
import java.util.UUID;

import com.banco.solicitudes.dominio.EstadoSolicitud;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data escribe la implementación: del nombre del método deduce el SQL. */
interface SolicitudJpaRepository extends JpaRepository<SolicitudEntidad, UUID> {

    boolean existsByDocumentoClienteAndCodigoProductoAndEstado(
            String documentoCliente, String codigoProducto, EstadoSolicitud estado);

    List<SolicitudEntidad> findByDocumentoClienteOrderByCreadaEnDesc(String documentoCliente);
}

package com.banco.solicitudes.infraestructura.persistencia;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.banco.solicitudes.dominio.EstadoSolicitud;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Spring Data escribe la implementación: del nombre del método deduce el SQL. */
interface SolicitudJpaRepository extends JpaRepository<SolicitudEntidad, UUID> {

    boolean existsByDocumentoClienteAndCodigoProductoAndEstado(
            String documentoCliente, String codigoProducto, EstadoSolicitud estado);

    List<SolicitudEntidad> findByDocumentoClienteOrderByCreadaEnDesc(String documentoCliente);

    /** Una sola orden para todas. Subir la versión avisa a quien esté aprobando alguna en ese momento. */
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE solicitudes
            SET estado = 'RECHAZADA', motivo_rechazo = :motivo, actualizada_en = :ahora, version = version + 1
            WHERE codigo_producto = :codigoProducto AND estado = 'PENDIENTE'
            """)
    int rechazarPendientes(String codigoProducto, String motivo, Instant ahora);
}

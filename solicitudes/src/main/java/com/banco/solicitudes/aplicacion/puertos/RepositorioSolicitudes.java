package com.banco.solicitudes.aplicacion.puertos;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.banco.solicitudes.dominio.Solicitud;

/** Lo que los casos de uso necesitan para guardar y buscar solicitudes, sin decir cómo. */
public interface RepositorioSolicitudes {

    /** @throws com.banco.solicitudes.dominio.excepciones.SolicitudRepetidaException si ya tiene una pendiente */
    Solicitud registrar(Solicitud solicitud);

    /**
     * Guarda el nuevo estado solo si la solicitud guardada sigue pendiente.
     *
     * @throws com.banco.solicitudes.dominio.excepciones.SolicitudNoPendienteException si alguien la cambió antes
     */
    Solicitud actualizar(Solicitud solicitud);

    /** Rechaza todas las pendientes de un producto y devuelve cuántas cambió. Las demás no se tocan. */
    int rechazarPendientes(String codigoProducto, String motivo, Instant ahora);

    Optional<Solicitud> buscarPorId(UUID id);

    boolean existePendiente(String documentoCliente, String codigoProducto);

    /** Las solicitudes de un cliente, de la más reciente a la más antigua. */
    List<Solicitud> listarPorCliente(String documentoCliente);
}

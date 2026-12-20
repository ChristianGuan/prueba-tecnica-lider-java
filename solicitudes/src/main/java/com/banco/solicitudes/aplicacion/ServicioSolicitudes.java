package com.banco.solicitudes.aplicacion;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.banco.solicitudes.aplicacion.puertos.CatalogoProductos;
import com.banco.solicitudes.aplicacion.puertos.RepositorioSolicitudes;
import com.banco.solicitudes.dominio.EstadoSolicitud;
import com.banco.solicitudes.dominio.Moneda;
import com.banco.solicitudes.dominio.ProductoConsultado;
import com.banco.solicitudes.dominio.Solicitud;
import com.banco.solicitudes.dominio.excepciones.ProductoDesactivadoException;
import com.banco.solicitudes.dominio.excepciones.SolicitudNoEncontradaException;
import com.banco.solicitudes.dominio.excepciones.SolicitudRepetidaException;
import org.springframework.stereotype.Service;

/**
 * Los pasos de cada operación. Las reglas están en {@link Solicitud}.
 *
 * <p>No usa {@code @Transactional}: mientras se espera a productos no se ocupa una conexión a la base
 * de datos. Cada llamada al repositorio guarda por su cuenta.
 */
@Service
public class ServicioSolicitudes {

    private final RepositorioSolicitudes repositorio;
    private final CatalogoProductos catalogo;

    public ServicioSolicitudes(RepositorioSolicitudes repositorio, CatalogoProductos catalogo) {
        this.repositorio = repositorio;
        this.catalogo = catalogo;
    }

    /** Si productos no responde, la consulta lanza un error y no se guarda nada. */
    public Solicitud crear(String documentoCliente, String codigoProducto, BigDecimal montoInicial, Moneda moneda) {
        // RN-5: no puede tener dos pendientes del mismo producto. El índice único cubre dos peticiones simultáneas
        if (repositorio.existePendiente(documentoCliente, codigoProducto)) {
            throw new SolicitudRepetidaException(codigoProducto);
        }
        Optional<ProductoConsultado> consultado = catalogo.consultar(codigoProducto);
        Solicitud solicitud = Solicitud.crear(
                documentoCliente, codigoProducto, montoInicial, moneda, consultado, ahora());
        return repositorio.registrar(solicitud);
    }

    /** Vuelve a consultar el producto: pudo desactivarse después de crear la solicitud. */
    public Solicitud aprobar(UUID id) {
        Solicitud solicitud = consultar(id);
        Optional<ProductoConsultado> consultado = catalogo.consultar(solicitud.codigoProducto());
        Solicitud revisada = repositorio.actualizar(solicitud.aprobar(consultado, ahora()));
        if (revisada.estado() == EstadoSolicitud.RECHAZADA) {
            // El rechazo ya quedó guardado. Con @Transactional, este error lo desharía.
            throw new ProductoDesactivadoException(revisada.codigoProducto());
        }
        return revisada;
    }

    /** Si el aviso llega dos veces, la segunda no encuentra pendientes y no cambia nada. */
    public int rechazarPendientes(String codigoProducto) {
        return repositorio.rechazarPendientes(codigoProducto, Solicitud.PRODUCTO_DESACTIVADO, ahora());
    }

    public Solicitud consultar(UUID id) {
        return repositorio.buscarPorId(id).orElseThrow(() -> new SolicitudNoEncontradaException(id));
    }

    public List<Solicitud> listarPorCliente(String documentoCliente) {
        return repositorio.listarPorCliente(documentoCliente);
    }

    /** PostgreSQL guarda microsegundos. Se recorta aquí para devolver lo mismo que queda guardado. */
    private static Instant ahora() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}

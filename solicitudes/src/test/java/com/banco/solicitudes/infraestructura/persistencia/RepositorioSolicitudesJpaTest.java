package com.banco.solicitudes.infraestructura.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.banco.solicitudes.dominio.EstadoSolicitud;
import com.banco.solicitudes.dominio.Moneda;
import com.banco.solicitudes.dominio.ProductoConsultado;
import com.banco.solicitudes.dominio.Solicitud;
import com.banco.solicitudes.dominio.excepciones.SolicitudNoPendienteException;
import com.banco.solicitudes.dominio.excepciones.SolicitudRepetidaException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@Testcontainers
@Import(RepositorioSolicitudesJpa.class)
class RepositorioSolicitudesJpaTest {

    private static final Instant HOY = Instant.parse("2026-12-19T15:00:00Z");
    private static final Instant MANANA = Instant.parse("2026-12-20T15:00:00Z");
    private static final String MARTA = "1020304050";
    private static final String LUISA = "5060708090";

    private static final Optional<ProductoConsultado> ACTIVO = producto(true);
    private static final Optional<ProductoConsultado> INACTIVO = producto(false);

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    private RepositorioSolicitudesJpa repositorio;

    @Autowired
    private EntityManager memoria;

    @Test
    @DisplayName("CA-10: guarda una solicitud y la recupera por su identificador")
    void guardaYRecupera() {
        Solicitud pendiente = repositorio.registrar(solicitud(MARTA, "CDT-001", ACTIVO, HOY));
        memoria.clear();

        assertThat(repositorio.buscarPorId(pendiente.id())).contains(pendiente);
        assertThat(repositorio.buscarPorId(UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName("CA-12: guarda una rechazada con su motivo")
    void guardaRechazada() {
        Solicitud rechazada = repositorio.registrar(solicitud(MARTA, "CDT-001", INACTIVO, HOY));
        memoria.clear();

        assertThat(repositorio.buscarPorId(rechazada.id()).orElseThrow().motivoRechazo())
                .isEqualTo("El producto está inactivo");
    }

    @Test
    @DisplayName("CA-14: la base de datos impide dos pendientes del mismo cliente y producto")
    void rechazaSegundaPendiente() {
        repositorio.registrar(solicitud(MARTA, "CDT-001", ACTIVO, HOY));

        assertThat(repositorio.existePendiente(MARTA, "CDT-001")).isTrue();
        assertThatThrownBy(() -> repositorio.registrar(solicitud(MARTA, "CDT-001", ACTIVO, HOY)))
                .isInstanceOf(SolicitudRepetidaException.class)
                .hasMessageContaining("CDT-001");
    }

    @Test
    @DisplayName("Permite pendientes de otro producto, de otro cliente y después de un rechazo")
    void permiteLasDemas() {
        repositorio.registrar(solicitud(MARTA, "CDT-001", INACTIVO, HOY));
        repositorio.registrar(solicitud(MARTA, "CDT-001", INACTIVO, HOY));
        assertThat(repositorio.existePendiente(MARTA, "CDT-001")).isFalse();

        repositorio.registrar(solicitud(MARTA, "CDT-001", ACTIVO, HOY));
        repositorio.registrar(solicitud(MARTA, "CDT-002", ACTIVO, HOY));
        repositorio.registrar(solicitud(LUISA, "CDT-001", ACTIVO, HOY));

        assertThat(repositorio.listarPorCliente(MARTA)).hasSize(4);
    }

    @Test
    @DisplayName("Lista solo las del cliente, de la más reciente a la más antigua")
    void listaPorCliente() {
        repositorio.registrar(solicitud(MARTA, "CDT-001", ACTIVO, HOY));
        repositorio.registrar(solicitud(MARTA, "CDT-002", ACTIVO, MANANA));
        repositorio.registrar(solicitud(LUISA, "CDT-003", ACTIVO, MANANA));

        assertThat(repositorio.listarPorCliente(MARTA)).extracting(Solicitud::codigoProducto)
                .containsExactly("CDT-002", "CDT-001");
    }

    @Test
    @DisplayName("CA-16: guarda la aprobación en la misma fila")
    void guardaAprobacion() {
        Solicitud pendiente = repositorio.registrar(solicitud(MARTA, "CDT-001", ACTIVO, HOY));

        repositorio.actualizar(pendiente.aprobar(ACTIVO, MANANA));
        memoria.clear();

        assertThat(repositorio.listarPorCliente(MARTA)).singleElement().satisfies(guardada -> {
            assertThat(guardada.estado()).isEqualTo(EstadoSolicitud.APROBADA);
            assertThat(guardada.actualizadaEn()).isEqualTo(MANANA);
        });
    }

    @Test
    @DisplayName("Una aprobación no pisa un rechazo guardado antes")
    void noPisaUnRechazoAnterior() {
        Solicitud leidaPorElAsesor = repositorio.registrar(solicitud(MARTA, "CDT-001", ACTIVO, HOY));
        repositorio.rechazarPendientes("CDT-001", "Producto desactivado", MANANA);
        memoria.clear();

        assertThatThrownBy(() -> repositorio.actualizar(leidaPorElAsesor.aprobar(ACTIVO, MANANA)))
                .isInstanceOf(SolicitudNoPendienteException.class)
                .hasMessageContaining("RECHAZADA");
    }

    @Test
    @DisplayName("Una aprobación no pisa un rechazo que llega mientras se guarda")
    void noPisaUnRechazoSimultaneo() {
        Solicitud leidaPorElAsesor = repositorio.registrar(solicitud(MARTA, "CDT-001", ACTIVO, HOY));
        // Sin limpiar la memoria, JPA todavía cree que está pendiente: solo la versión descubre el cambio.
        repositorio.rechazarPendientes("CDT-001", "Producto desactivado", MANANA);

        assertThatThrownBy(() -> repositorio.actualizar(leidaPorElAsesor.aprobar(ACTIVO, MANANA)))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    @DisplayName("CA-19: rechaza todas las pendientes del producto y no toca las demás")
    void rechazaPendientes() {
        Solicitud deMarta = repositorio.registrar(solicitud(MARTA, "CDT-001", ACTIVO, HOY));
        Solicitud deLuisa = repositorio.registrar(solicitud(LUISA, "CDT-001", ACTIVO, HOY));
        Solicitud deOtroProducto = repositorio.registrar(solicitud(MARTA, "AHO-001", ACTIVO, HOY));
        Solicitud aprobada = repositorio.actualizar(
                repositorio.registrar(solicitud("3030303030", "CDT-001", ACTIVO, HOY)).aprobar(ACTIVO, HOY));

        int cambiadas = repositorio.rechazarPendientes("CDT-001", "Producto desactivado", MANANA);
        memoria.clear();

        assertThat(cambiadas).isEqualTo(2);
        for (Solicitud pendiente : List.of(deMarta, deLuisa)) {
            Solicitud guardada = repositorio.buscarPorId(pendiente.id()).orElseThrow();
            assertThat(guardada.estado()).isEqualTo(EstadoSolicitud.RECHAZADA);
            assertThat(guardada.motivoRechazo()).isEqualTo("Producto desactivado");
            assertThat(guardada.creadaEn()).isEqualTo(HOY);
            assertThat(guardada.actualizadaEn()).isEqualTo(MANANA);
        }
        assertThat(repositorio.buscarPorId(deOtroProducto.id())).contains(deOtroProducto);
        assertThat(repositorio.buscarPorId(aprobada.id())).contains(aprobada);
    }

    private static Solicitud solicitud(String documento, String codigo, Optional<ProductoConsultado> producto,
                                       Instant fecha) {
        return Solicitud.crear(documento, codigo, new BigDecimal("1500000.00"), Moneda.COP, producto, fecha);
    }

    private static Optional<ProductoConsultado> producto(boolean activo) {
        return Optional.of(new ProductoConsultado(activo, Moneda.COP, new BigDecimal("1000000")));
    }
}

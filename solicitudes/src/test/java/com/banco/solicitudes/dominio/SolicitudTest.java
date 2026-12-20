package com.banco.solicitudes.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.banco.solicitudes.dominio.excepciones.SolicitudNoPendienteException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SolicitudTest {

    private static final Instant HOY = Instant.parse("2026-12-19T15:00:00Z");
    private static final Instant MANANA = Instant.parse("2026-12-20T15:00:00Z");

    private static final Optional<ProductoConsultado> ACTIVO = producto(true);
    private static final Optional<ProductoConsultado> INACTIVO = producto(false);
    private static final Optional<ProductoConsultado> NO_EXISTE = Optional.empty();

    @ParameterizedTest
    @CsvSource({"1500000", "1000000", "1000000.00"})
    @DisplayName("CA-10 y CA-11: queda pendiente si el monto supera o iguala el mínimo")
    void quedaPendiente(BigDecimal monto) {
        Solicitud solicitud = crear(monto, Moneda.COP, ACTIVO);

        assertThat(solicitud.id()).isNotNull();
        assertThat(solicitud.estado()).isEqualTo(EstadoSolicitud.PENDIENTE);
        assertThat(solicitud.motivoRechazo()).isNull();
        assertThat(solicitud.creadaEn()).isEqualTo(HOY);
    }

    @Test
    @DisplayName("CA-12: se rechaza si el producto no existe")
    void rechazaProductoInexistente() {
        comprobarRechazo(crear(new BigDecimal("1500000"), Moneda.COP, NO_EXISTE), "El producto no existe");
    }

    @Test
    @DisplayName("CA-12: se rechaza si el producto está inactivo")
    void rechazaProductoInactivo() {
        comprobarRechazo(crear(new BigDecimal("1500000"), Moneda.COP, INACTIVO), "El producto está inactivo");
    }

    @Test
    @DisplayName("CA-12: se rechaza si la moneda es otra")
    void rechazaOtraMoneda() {
        comprobarRechazo(crear(new BigDecimal("1500000"), Moneda.USD, ACTIVO),
                "La moneda no coincide con la del producto");
    }

    @Test
    @DisplayName("CA-12: se rechaza si falta un centavo para el mínimo")
    void rechazaMontoInsuficiente() {
        comprobarRechazo(crear(new BigDecimal("999999.99"), Moneda.COP, ACTIVO),
                "El monto inicial no cubre el monto mínimo de apertura");
    }

    @Test
    @DisplayName("Si incumple varias condiciones, informa la primera")
    void informaElPrimerMotivo() {
        BigDecimal insuficiente = new BigDecimal("1");

        comprobarRechazo(crear(insuficiente, Moneda.USD, INACTIVO), "El producto está inactivo");
        comprobarRechazo(crear(insuficiente, Moneda.USD, ACTIVO), "La moneda no coincide con la del producto");
    }

    @Test
    @DisplayName("CA-16: aprueba una pendiente si el producto sigue activo")
    void aprueba() {
        Solicitud pendiente = pendiente();

        Solicitud aprobada = pendiente.aprobar(ACTIVO, MANANA);

        assertThat(aprobada.estado()).isEqualTo(EstadoSolicitud.APROBADA);
        assertThat(aprobada.id()).isEqualTo(pendiente.id());
        assertThat(aprobada.creadaEn()).isEqualTo(HOY);
        assertThat(aprobada.actualizadaEn()).isEqualTo(MANANA);
    }

    @Test
    @DisplayName("Al aprobar, la rechaza si el producto ya no está activo")
    void aprobarRechazaSiElProductoSeDesactivo() {
        comprobarRechazo(pendiente().aprobar(INACTIVO, MANANA), "Producto desactivado");
        comprobarRechazo(pendiente().aprobar(NO_EXISTE, MANANA), "Producto desactivado");
    }

    @Test
    @DisplayName("Al aprobar se mantienen las condiciones aceptadas al crear")
    void aprobarNoRevisaOtraVezElMonto() {
        Optional<ProductoConsultado> conMinimoMayor =
                Optional.of(new ProductoConsultado(true, Moneda.COP, new BigDecimal("9000000")));

        assertThat(pendiente().aprobar(conMinimoMayor, MANANA).estado()).isEqualTo(EstadoSolicitud.APROBADA);
    }

    @Test
    @DisplayName("CA-17: no se aprueba una solicitud aprobada ni una rechazada")
    void noApruebaUnaFinalizada() {
        Solicitud aprobada = pendiente().aprobar(ACTIVO, HOY);
        Solicitud rechazada = crear(new BigDecimal("1500000"), Moneda.COP, NO_EXISTE);

        assertThatThrownBy(() -> aprobada.aprobar(ACTIVO, MANANA))
                .isInstanceOf(SolicitudNoPendienteException.class)
                .hasMessageContaining("APROBADA");
        assertThatThrownBy(() -> rechazada.aprobar(ACTIVO, MANANA))
                .isInstanceOf(SolicitudNoPendienteException.class)
                .hasMessageContaining("RECHAZADA");
    }

    @ParameterizedTest
    @CsvSource({"RECHAZADA,", "PENDIENTE,Un motivo", "APROBADA,Un motivo"})
    @DisplayName("No existe una rechazada sin motivo, ni un motivo en otro estado")
    void estadoYMotivoVanJuntos(EstadoSolicitud estado, String motivo) {
        assertThatThrownBy(() -> new Solicitud(UUID.randomUUID(), "1020304050", "CDT-001",
                BigDecimal.TEN, Moneda.COP, estado, motivo, HOY, HOY))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static void comprobarRechazo(Solicitud solicitud, String motivo) {
        assertThat(solicitud.estado()).isEqualTo(EstadoSolicitud.RECHAZADA);
        assertThat(solicitud.motivoRechazo()).isEqualTo(motivo);
    }

    private static Solicitud pendiente() {
        return crear(new BigDecimal("1500000"), Moneda.COP, ACTIVO);
    }

    private static Solicitud crear(BigDecimal monto, Moneda moneda, Optional<ProductoConsultado> producto) {
        return Solicitud.crear("1020304050", "CDT-001", monto, moneda, producto, HOY);
    }

    /** CDT en pesos con un mínimo de un millón. */
    private static Optional<ProductoConsultado> producto(boolean activo) {
        return Optional.of(new ProductoConsultado(activo, Moneda.COP, new BigDecimal("1000000")));
    }
}

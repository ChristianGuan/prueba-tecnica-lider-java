package com.banco.solicitudes.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import com.banco.solicitudes.aplicacion.puertos.CatalogoProductos;
import com.banco.solicitudes.aplicacion.puertos.RepositorioSolicitudes;
import com.banco.solicitudes.dominio.EstadoSolicitud;
import com.banco.solicitudes.dominio.Moneda;
import com.banco.solicitudes.dominio.ProductoConsultado;
import com.banco.solicitudes.dominio.Solicitud;
import com.banco.solicitudes.dominio.excepciones.ProductoDesactivadoException;
import com.banco.solicitudes.dominio.excepciones.ProductosNoDisponibleException;
import com.banco.solicitudes.dominio.excepciones.SolicitudNoPendienteException;
import com.banco.solicitudes.dominio.excepciones.SolicitudRepetidaException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Comprueba los pasos de cada operación. Mockito simula la base de datos y las respuestas de productos. */
@ExtendWith(MockitoExtension.class)
class ServicioSolicitudesTest {

    private static final Instant AYER = Instant.parse("2026-12-18T15:00:00Z");
    private static final String MARTA = "1020304050";
    private static final BigDecimal MONTO = new BigDecimal("1500000");
    private static final Optional<ProductoConsultado> ACTIVO = producto(true);
    private static final Optional<ProductoConsultado> INACTIVO = producto(false);

    @Mock
    private RepositorioSolicitudes repositorio;

    @Mock
    private CatalogoProductos catalogo;

    @InjectMocks
    private ServicioSolicitudes servicio;

    @Test
    @DisplayName("CA-10: guarda la solicitud con lo que respondió productos")
    void crear() {
        when(catalogo.consultar("CDT-001")).thenReturn(ACTIVO);
        when(repositorio.registrar(any())).thenAnswer(llamada -> llamada.getArgument(0));

        Solicitud creada = servicio.crear(MARTA, "CDT-001", MONTO, Moneda.COP);

        assertThat(creada.estado()).isEqualTo(EstadoSolicitud.PENDIENTE);
        verify(repositorio).registrar(creada);
    }

    @Test
    @DisplayName("CA-13: si productos no responde, no guarda nada")
    void crearSinProductos() {
        when(catalogo.consultar("CDT-001")).thenThrow(productosApagado());

        assertThatThrownBy(() -> servicio.crear(MARTA, "CDT-001", MONTO, Moneda.COP))
                .isInstanceOf(ProductosNoDisponibleException.class);

        verify(repositorio, never()).registrar(any());
    }

    @Test
    @DisplayName("CA-14: si ya tiene una pendiente, ni siquiera consulta a productos")
    void crearRepetida() {
        when(repositorio.existePendiente(MARTA, "CDT-001")).thenReturn(true);

        assertThatThrownBy(() -> servicio.crear(MARTA, "CDT-001", MONTO, Moneda.COP))
                .isInstanceOf(SolicitudRepetidaException.class);

        verifyNoInteractions(catalogo);
        verify(repositorio, never()).registrar(any());
    }

    @Test
    @DisplayName("CA-18: si productos no responde, no aprueba")
    void aprobarSinProductos() {
        Solicitud pendiente = guardada(pendiente());
        when(catalogo.consultar("CDT-001")).thenThrow(productosApagado());

        assertThatThrownBy(() -> servicio.aprobar(pendiente.id())).isInstanceOf(ProductosNoDisponibleException.class);

        verify(repositorio, never()).actualizar(any());
    }

    @Test
    @DisplayName("Si el producto ya no está activo, guarda el rechazo y lo informa")
    void aprobarConProductoInactivo() {
        Solicitud pendiente = guardada(pendiente());
        when(catalogo.consultar("CDT-001")).thenReturn(INACTIVO);
        when(repositorio.actualizar(any())).thenAnswer(llamada -> llamada.getArgument(0));

        assertThatThrownBy(() -> servicio.aprobar(pendiente.id())).isInstanceOf(ProductoDesactivadoException.class);

        ArgumentCaptor<Solicitud> guardada = ArgumentCaptor.forClass(Solicitud.class);
        verify(repositorio).actualizar(guardada.capture());
        assertThat(guardada.getValue().estado()).isEqualTo(EstadoSolicitud.RECHAZADA);
        assertThat(guardada.getValue().motivoRechazo()).isEqualTo("Producto desactivado");
    }

    @Test
    @DisplayName("CA-17: no guarda nada si la solicitud ya estaba aprobada")
    void aprobarDosVeces() {
        Solicitud aprobada = guardada(pendiente().aprobar(ACTIVO, AYER));
        when(catalogo.consultar("CDT-001")).thenReturn(ACTIVO);

        assertThatThrownBy(() -> servicio.aprobar(aprobada.id())).isInstanceOf(SolicitudNoPendienteException.class);

        verify(repositorio, never()).actualizar(any());
    }

    @Test
    @DisplayName("CA-19: rechaza las pendientes del producto con el motivo que pide el banco")
    void rechazarPendientes() {
        when(repositorio.rechazarPendientes(eq("CDT-001"), eq("Producto desactivado"), any())).thenReturn(3);

        assertThat(servicio.rechazarPendientes("CDT-001")).isEqualTo(3);
    }

    private Solicitud guardada(Solicitud solicitud) {
        when(repositorio.buscarPorId(solicitud.id())).thenReturn(Optional.of(solicitud));
        return solicitud;
    }

    private static Solicitud pendiente() {
        return Solicitud.crear(MARTA, "CDT-001", MONTO, Moneda.COP, ACTIVO, AYER);
    }

    private static Optional<ProductoConsultado> producto(boolean activo) {
        return Optional.of(new ProductoConsultado(activo, Moneda.COP, new BigDecimal("1000000")));
    }

    private static ProductosNoDisponibleException productosApagado() {
        return new ProductosNoDisponibleException(new RuntimeException("conexión rechazada"));
    }
}

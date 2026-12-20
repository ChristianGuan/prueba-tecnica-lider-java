package com.banco.productos.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import com.banco.productos.aplicacion.puertos.FiltroProductos;
import com.banco.productos.aplicacion.puertos.PublicadorEventos;
import com.banco.productos.aplicacion.puertos.RepositorioProductos;
import com.banco.productos.dominio.EstadoProducto;
import com.banco.productos.dominio.Moneda;
import com.banco.productos.dominio.Producto;
import com.banco.productos.dominio.TipoProducto;
import com.banco.productos.dominio.excepciones.ProductoInactivoException;
import com.banco.productos.dominio.excepciones.ProductoNoEncontradoException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Comprueba los pasos de cada operación. Mockito simula la base de datos y el envío de eventos. */
@ExtendWith(MockitoExtension.class)
class ServicioProductosTest {

    private static final Instant AYER = Instant.parse("2026-12-18T15:00:00Z");
    private static final DatosProducto DATOS = new DatosProducto("CDT 360 días", TipoProducto.CDT, null,
            new BigDecimal("10.00"), new BigDecimal("500000.00"), Moneda.COP);

    @Mock
    private RepositorioProductos repositorio;

    @Mock
    private PublicadorEventos eventos;

    @InjectMocks
    private ServicioProductos servicio;

    @Test
    @DisplayName("Consultar un código que no existe lanza el error de no encontrado")
    void consultarInexistente() {
        when(repositorio.buscarPorCodigo("NO-EXISTE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.consultar("NO-EXISTE"))
                .isInstanceOf(ProductoNoEncontradoException.class)
                .hasMessageContaining("NO-EXISTE");
    }

    @Test
    @DisplayName("CA-08: sin filtro de estado, pide solo los activos y conserva los demás filtros")
    void listarSinEstado() {
        BigDecimal minima = new BigDecimal("8");

        servicio.listar(new FiltroProductos(TipoProducto.CDT, null, minima, null), 0, 20);

        verify(repositorio).listar(new FiltroProductos(TipoProducto.CDT, EstadoProducto.ACTIVO, minima, null), 0, 20);
    }

    @Test
    @DisplayName("CA-07: no guarda nada si el producto está inactivo")
    void actualizarInactivo() {
        when(repositorio.buscarPorCodigo("CDT-001")).thenReturn(Optional.of(producto(EstadoProducto.INACTIVO)));

        assertThatThrownBy(() -> servicio.actualizar("CDT-001", DATOS))
                .isInstanceOf(ProductoInactivoException.class);

        verify(repositorio, never()).actualizar(any());
    }

    @Test
    @DisplayName("CA-19: desactivar guarda el producto como inactivo y avisa con la misma fecha")
    void desactivar() {
        when(repositorio.buscarPorCodigo("CDT-001")).thenReturn(Optional.of(producto(EstadoProducto.ACTIVO)));
        when(repositorio.actualizar(any())).thenAnswer(llamada -> llamada.getArgument(0));

        servicio.desactivar("CDT-001");

        ArgumentCaptor<Producto> guardado = ArgumentCaptor.forClass(Producto.class);
        verify(repositorio).actualizar(guardado.capture());
        assertThat(guardado.getValue().estado()).isEqualTo(EstadoProducto.INACTIVO);
        assertThat(guardado.getValue().actualizadoEn()).isAfter(AYER);
        verify(eventos).productoDesactivado("CDT-001", guardado.getValue().actualizadoEn());
    }

    @Test
    @DisplayName("Desactivar un producto ya inactivo no guarda nada ni avisa otra vez")
    void desactivarInactivo() {
        when(repositorio.buscarPorCodigo("CDT-001")).thenReturn(Optional.of(producto(EstadoProducto.INACTIVO)));

        servicio.desactivar("CDT-001");

        verify(repositorio, never()).actualizar(any());
        verifyNoInteractions(eventos);
    }

    private static Producto producto(EstadoProducto estado) {
        return Producto.registrar("CDT-001", "CDT 180 días", TipoProducto.CDT, null,
                new BigDecimal("9.50"), new BigDecimal("1000000.00"), Moneda.COP, estado, AYER);
    }
}

package com.banco.productos.infraestructura.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.banco.productos.aplicacion.puertos.FiltroProductos;
import com.banco.productos.aplicacion.puertos.Pagina;
import com.banco.productos.dominio.EstadoProducto;
import com.banco.productos.dominio.Moneda;
import com.banco.productos.dominio.Producto;
import com.banco.productos.dominio.TipoProducto;
import com.banco.productos.dominio.excepciones.CodigoRepetidoException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@Testcontainers
@Import(RepositorioProductosJpa.class)
class RepositorioProductosJpaTest {

    private static final Instant HOY = Instant.parse("2026-12-19T15:00:00Z");
    private static final Instant MANANA = Instant.parse("2026-12-20T15:00:00Z");
    private static final FiltroProductos SIN_FILTROS = new FiltroProductos(null, null, null, null);

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    private RepositorioProductosJpa repositorio;

    @Autowired
    private JdbcTemplate sql;

    @Test
    @DisplayName("CA-01: guarda un producto y lo recupera por su código")
    void guardaYRecupera() {
        repositorio.registrar(producto("CDT-001", TipoProducto.CDT, "9.50"));

        Producto encontrado = repositorio.buscarPorCodigo("CDT-001").orElseThrow();

        assertThat(encontrado).isEqualTo(producto("CDT-001", TipoProducto.CDT, "9.50"));
        assertThat(repositorio.buscarPorCodigo("NO-EXISTE")).isEmpty();
    }

    @Test
    @DisplayName("CA-02: no permite dos productos con el mismo código")
    void rechazaCodigoRepetido() {
        repositorio.registrar(producto("CDT-001", TipoProducto.CDT, "9.50"));

        assertThatThrownBy(() -> repositorio.registrar(producto("CDT-001", TipoProducto.CDT, "8.00")))
                .isInstanceOf(CodigoRepetidoException.class)
                .hasMessageContaining("CDT-001");
    }

    @Test
    @DisplayName("Actualizar cambia la fila existente, no crea otra")
    void actualizaLaMismaFila() {
        Producto original = repositorio.registrar(producto("CDT-001", TipoProducto.CDT, "9.50"));

        repositorio.actualizar(original.desactivar(MANANA));

        Pagina<Producto> todos = repositorio.listar(SIN_FILTROS, 0, 10);
        assertThat(todos.total()).isEqualTo(1);
        assertThat(todos.elementos().getFirst().estado()).isEqualTo(EstadoProducto.INACTIVO);
        assertThat(todos.elementos().getFirst().actualizadoEn()).isEqualTo(MANANA);
    }

    @Test
    @DisplayName("CA-08 y CA-09: filtra por tipo, estado y rango de tasa")
    void filtra() {
        repositorio.registrar(producto("AHO-001", TipoProducto.CUENTA_AHORROS, "2.00"));
        repositorio.registrar(producto("CDT-001", TipoProducto.CDT, "8.00"));
        repositorio.registrar(producto("CDT-002", TipoProducto.CDT, "10.00"));
        repositorio.registrar(producto("CDT-003", TipoProducto.CDT, "12.00").desactivar(HOY));

        assertThat(codigos(new FiltroProductos(TipoProducto.CDT, null, null, null)))
                .containsExactly("CDT-001", "CDT-002", "CDT-003");
        assertThat(codigos(new FiltroProductos(null, EstadoProducto.ACTIVO, null, null)))
                .containsExactly("AHO-001", "CDT-001", "CDT-002");
        assertThat(codigos(new FiltroProductos(null, null, new BigDecimal("8"), new BigDecimal("10"))))
                .containsExactly("CDT-001", "CDT-002");
        assertThat(codigos(new FiltroProductos(TipoProducto.CDT, EstadoProducto.ACTIVO, new BigDecimal("9"), null)))
                .containsExactly("CDT-002");
    }

    @Test
    @DisplayName("CA-09: entrega los productos por páginas")
    void pagina() {
        for (int i = 1; i <= 5; i++) {
            repositorio.registrar(producto("CDT-00" + i, TipoProducto.CDT, "9.50"));
        }

        Pagina<Producto> segunda = repositorio.listar(SIN_FILTROS, 1, 2);

        assertThat(segunda.elementos()).extracting(Producto::codigo).containsExactly("CDT-003", "CDT-004");
        assertThat(segunda.total()).isEqualTo(5);
    }

    @Test
    @DisplayName("CA-23: la consulta por código usa el índice único")
    void consultaPorCodigoUsaIndice() {
        sql.execute("""
                INSERT INTO productos (codigo, nombre, tipo, tasa_interes_anual, monto_minimo_apertura,
                                       moneda, estado, creado_en, actualizado_en, version)
                SELECT 'P-' || n, 'Producto', 'CDT', 9.5, 0, 'COP', 'ACTIVO', now(), now(), 0
                FROM generate_series(1, 10000) n
                """);
        sql.execute("ANALYZE productos");

        String plan = String.join("\n",
                sql.queryForList("EXPLAIN SELECT * FROM productos WHERE codigo = 'P-5000'", String.class));

        assertThat(plan).contains("Index Scan using uk_productos_codigo");
    }

    private List<String> codigos(FiltroProductos filtro) {
        return repositorio.listar(filtro, 0, 10).elementos().stream().map(Producto::codigo).toList();
    }

    private static Producto producto(String codigo, TipoProducto tipo, String tasa) {
        return Producto.registrar(codigo, "Producto " + codigo, tipo, "Descripción",
                new BigDecimal(tasa), new BigDecimal("1000000.00"), Moneda.COP, EstadoProducto.ACTIVO, HOY);
    }
}

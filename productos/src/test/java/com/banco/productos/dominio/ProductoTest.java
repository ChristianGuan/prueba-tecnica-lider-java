package com.banco.productos.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;

import com.banco.productos.dominio.excepciones.ProductoInactivoException;
import com.banco.productos.dominio.excepciones.ReglaDeNegocioException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class ProductoTest {

    private static final Instant HOY = Instant.parse("2026-12-19T15:00:00Z");
    private static final Instant MANANA = Instant.parse("2026-12-20T15:00:00Z");

    @Test
    @DisplayName("CA-01: registra un producto con sus datos y sus fechas")
    void registraProducto() {
        Producto producto = cdtEnPesos();

        assertThat(producto.codigo()).isEqualTo("CDT-001");
        assertThat(producto.estaActivo()).isTrue();
        assertThat(producto.creadoEn()).isEqualTo(HOY);
        assertThat(producto.actualizadoEn()).isEqualTo(HOY);
    }

    @Test
    @DisplayName("Acepta un nombre de 100 caracteres y rechaza uno de 101")
    void validaLargoDelNombre() {
        assertThat(conNombre("a".repeat(100)).nombre()).hasSize(100);
        assertThatThrownBy(() -> conNombre("a".repeat(101)))
                .isInstanceOf(ReglaDeNegocioException.class)
                .hasMessageContaining("100 caracteres");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "100"})
    @DisplayName("CA-03: acepta las tasas exactas de 0 y 100")
    void aceptaTasasLimite(String tasa) {
        assertThat(conTasa(tasa).tasaInteresAnual()).isEqualByComparingTo(tasa);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "100.01"})
    @DisplayName("CA-04: rechaza tasas fuera de 0 a 100")
    void rechazaTasasFueraDeRango(String tasa) {
        assertThatThrownBy(() -> conTasa(tasa))
                .isInstanceOf(ReglaDeNegocioException.class)
                .hasMessageContaining("entre 0 y 100");
    }

    @Test
    @DisplayName("CA-04: rechaza un monto mínimo negativo y acepta cero")
    void validaMontoMinimo() {
        assertThatThrownBy(() -> conMontoMinimo("-1"))
                .isInstanceOf(ReglaDeNegocioException.class)
                .hasMessageContaining("no puede ser negativo");
        assertThat(conMontoMinimo("0").montoMinimoApertura()).isZero();
    }

    @ParameterizedTest
    @EnumSource(value = TipoProducto.class, names = {"CUENTA_CORRIENTE", "TARJETA_CREDITO", "CREDITO_CONSUMO"})
    @DisplayName("CA-05: rechaza en USD los tipos no permitidos")
    void rechazaDolares(TipoProducto tipo) {
        assertThatThrownBy(() -> enDolares(tipo))
                .isInstanceOf(ReglaDeNegocioException.class)
                .hasMessageContaining("En USD solo se permiten");
    }

    @ParameterizedTest
    @EnumSource(value = TipoProducto.class, names = {"CUENTA_AHORROS", "CDT"})
    @DisplayName("CA-05: acepta en USD cuentas de ahorros y CDT")
    void aceptaDolares(TipoProducto tipo) {
        assertThat(enDolares(tipo).moneda()).isEqualTo(Moneda.USD);
    }

    @Test
    @DisplayName("Actualizar conserva el código y la fecha de creación")
    void actualizaProducto() {
        Producto actualizado = cdtEnPesos().actualizar("CDT 360 días", TipoProducto.CDT, "Nuevo plazo",
                new BigDecimal("10"), new BigDecimal("2000000"), Moneda.COP, MANANA);

        assertThat(actualizado.nombre()).isEqualTo("CDT 360 días");
        assertThat(actualizado.codigo()).isEqualTo("CDT-001");
        assertThat(actualizado.creadoEn()).isEqualTo(HOY);
        assertThat(actualizado.actualizadoEn()).isEqualTo(MANANA);
    }

    @Test
    @DisplayName("CA-06: las reglas también se aplican al actualizar")
    void actualizarRespetaLasReglas() {
        Producto cdt = cdtEnPesos();

        assertThatThrownBy(() -> cdt.actualizar("Tarjeta", TipoProducto.TARJETA_CREDITO, "",
                new BigDecimal("25"), BigDecimal.ZERO, Moneda.USD, MANANA))
                .isInstanceOf(ReglaDeNegocioException.class);
    }

    @Test
    @DisplayName("CA-07: un producto inactivo no se puede actualizar")
    void noActualizaInactivo() {
        Producto inactivo = cdtEnPesos().desactivar(HOY);

        assertThatThrownBy(() -> inactivo.actualizar("Otro", TipoProducto.CDT, "",
                BigDecimal.TEN, BigDecimal.ZERO, Moneda.COP, MANANA))
                .isInstanceOf(ProductoInactivoException.class)
                .hasMessageContaining("CDT-001");
    }

    @Test
    @DisplayName("Desactivar cambia el estado; repetirlo no cambia nada")
    void desactivaProducto() {
        Producto inactivo = cdtEnPesos().desactivar(MANANA);

        assertThat(inactivo.estaActivo()).isFalse();
        assertThat(inactivo.actualizadoEn()).isEqualTo(MANANA);
        assertThat(inactivo.desactivar(MANANA.plusSeconds(60))).isSameAs(inactivo);
    }

    private static Producto cdtEnPesos() {
        return crear(TipoProducto.CDT, "9.5", "1000000", Moneda.COP);
    }

    private static Producto conNombre(String nombre) {
        return Producto.registrar("CDT-001", nombre, TipoProducto.CDT, "Depósito a término",
                new BigDecimal("9.5"), new BigDecimal("1000000"), Moneda.COP, EstadoProducto.ACTIVO, HOY);
    }

    private static Producto conTasa(String tasa) {
        return crear(TipoProducto.CDT, tasa, "1000000", Moneda.COP);
    }

    private static Producto conMontoMinimo(String monto) {
        return crear(TipoProducto.CDT, "9.5", monto, Moneda.COP);
    }

    private static Producto enDolares(TipoProducto tipo) {
        return crear(tipo, "2.5", "100", Moneda.USD);
    }

    private static Producto crear(TipoProducto tipo, String tasa, String monto, Moneda moneda) {
        return Producto.registrar("CDT-001", "CDT 180 días", tipo, "Depósito a término",
                new BigDecimal(tasa), new BigDecimal(monto), moneda, EstadoProducto.ACTIVO, HOY);
    }
}

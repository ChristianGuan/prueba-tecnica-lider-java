package com.banco.solicitudes.infraestructura.clienteproductos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Executors;

import com.banco.solicitudes.dominio.Moneda;
import com.banco.solicitudes.dominio.ProductoConsultado;
import com.banco.solicitudes.dominio.excepciones.ProductosNoDisponibleException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.http.client.HttpClientAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

/** Un servidor HTTP de verdad simula las respuestas de productos, así también se prueban los tiempos de espera. */
@SpringBootTest(classes = CatalogoProductosRest.class, webEnvironment = WebEnvironment.NONE)
@ImportAutoConfiguration({JacksonAutoConfiguration.class, HttpMessageConvertersAutoConfiguration.class,
        HttpClientAutoConfiguration.class, RestClientAutoConfiguration.class})
class CatalogoProductosRestTest {

    private static final HttpServer SIMULADO = iniciarServidor();

    private static volatile int codigoHttp;
    private static volatile String cuerpo;
    private static volatile Duration demora;
    private static volatile String rutaPedida;

    @Autowired
    private CatalogoProductosRest catalogo;

    @DynamicPropertySource
    static void apuntarAlServidorSimulado(DynamicPropertyRegistry propiedades) {
        propiedades.add("productos.url", () -> "http://localhost:" + SIMULADO.getAddress().getPort());
    }

    @AfterAll
    static void apagarServidor() {
        SIMULADO.stop(0);
    }

    @Test
    @DisplayName("Lee solo lo que necesita de un producto activo")
    void productoActivo() {
        productosResponde(200, """
                {"codigo": "CDT-001", "nombre": "CDT 180 días", "estado": "ACTIVO", "moneda": "COP",
                 "montoMinimoApertura": 1000000.00, "campoNuevo": "se ignora"}
                """);

        assertThat(catalogo.consultar("CDT-001"))
                .contains(new ProductoConsultado(true, Moneda.COP, new BigDecimal("1000000.00")));
        assertThat(rutaPedida).isEqualTo("/api/v1/productos/CDT-001");
    }

    @Test
    @DisplayName("Distingue un producto inactivo")
    void productoInactivo() {
        productosResponde(200, """
                {"estado": "INACTIVO", "moneda": "USD", "montoMinimoApertura": 100}
                """);

        assertThat(catalogo.consultar("AHO-001").orElseThrow().activo()).isFalse();
    }

    @Test
    @DisplayName("Un 404 significa que el producto no existe")
    void productoInexistente() {
        productosResponde(404, """
                {"title": "No encontrado", "status": 404}
                """);

        assertThat(catalogo.consultar("XYZ")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 500, 503})
    @DisplayName("CA-13: cualquier otro error significa que no se sabe")
    void errorDeProductos(int codigo) {
        productosResponde(codigo, "{}");

        assertThatThrownBy(() -> catalogo.consultar("CDT-001")).isInstanceOf(ProductosNoDisponibleException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "", "esto no es JSON", "{\"estado\": \"ACTIVO\", \"moneda\": \"COP\"}"})
    @DisplayName("CA-13: una respuesta 200 sin los datos necesarios no se interpreta")
    void respuestaIncompleta(String respuesta) {
        productosResponde(200, respuesta);

        assertThatThrownBy(() -> catalogo.consultar("CDT-001")).isInstanceOf(ProductosNoDisponibleException.class);
    }

    @Test
    @DisplayName("CA-13: deja de esperar a los 2 segundos")
    void productosLento() {
        productosResponde(200, """
                {"estado": "ACTIVO", "moneda": "COP", "montoMinimoApertura": 0}
                """);
        demora = Duration.ofSeconds(5);
        Instant inicio = Instant.now();

        assertThatThrownBy(() -> catalogo.consultar("CDT-001")).isInstanceOf(ProductosNoDisponibleException.class);

        assertThat(Duration.between(inicio, Instant.now())).isBetween(Duration.ofMillis(1900), Duration.ofSeconds(4));
    }

    @Test
    @DisplayName("CA-13: productos apagado")
    void productosApagado() {
        CatalogoProductosRest sinServidor = new CatalogoProductosRest(RestClient.builder(), "http://localhost:1");

        assertThatThrownBy(() -> sinServidor.consultar("CDT-001"))
                .isInstanceOf(ProductosNoDisponibleException.class)
                .hasMessageContaining("Intente de nuevo");
    }

    private static void productosResponde(int codigo, String json) {
        codigoHttp = codigo;
        cuerpo = json;
        demora = Duration.ZERO;
    }

    private static HttpServer iniciarServidor() {
        try {
            HttpServer servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            servidor.setExecutor(Executors.newCachedThreadPool(tarea -> {
                Thread hilo = new Thread(tarea);
                hilo.setDaemon(true);
                return hilo;
            }));
            servidor.createContext("/", peticion -> {
                rutaPedida = peticion.getRequestURI().getPath();
                esperar(demora);
                byte[] datos = cuerpo.getBytes(StandardCharsets.UTF_8);
                peticion.getResponseHeaders().add("Content-Type", "application/json");
                peticion.sendResponseHeaders(codigoHttp, datos.length == 0 ? -1 : datos.length);
                peticion.getResponseBody().write(datos);
                peticion.close();
            });
            servidor.start();
            return servidor;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void esperar(Duration tiempo) {
        try {
            Thread.sleep(tiempo);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

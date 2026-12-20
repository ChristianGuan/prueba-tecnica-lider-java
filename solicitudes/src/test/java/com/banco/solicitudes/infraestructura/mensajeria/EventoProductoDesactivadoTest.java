package com.banco.solicitudes.infraestructura.mensajeria;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import com.banco.solicitudes.aplicacion.ServicioSolicitudes;
import com.banco.solicitudes.aplicacion.puertos.CatalogoProductos;
import com.banco.solicitudes.aplicacion.puertos.RepositorioSolicitudes;
import com.banco.solicitudes.dominio.EstadoSolicitud;
import com.banco.solicitudes.dominio.Moneda;
import com.banco.solicitudes.dominio.ProductoConsultado;
import com.banco.solicitudes.dominio.Solicitud;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Envía mensajes a un RabbitMQ real, con el JSON que publica productos, y revisa PostgreSQL. */
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.retry.initial-interval=50ms")
@Testcontainers
class EventoProductoDesactivadoTest {

    private static final String MARTA = "1020304050";
    private static final String LUISA = "5060708090";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:4.4.2-management");

    @Autowired
    private ServicioSolicitudes servicio;

    @Autowired
    private RabbitTemplate mensajes;

    @Autowired
    private JdbcTemplate sql;

    @MockitoBean
    private CatalogoProductos catalogo;

    /** El repositorio real; una prueba hace que falle dos veces. */
    @MockitoSpyBean
    private RepositorioSolicitudes repositorio;

    @BeforeEach
    void empezarSinSolicitudes() {
        sql.update("DELETE FROM solicitudes");
        when(catalogo.consultar(anyString())).thenReturn(Optional.of(
                new ProductoConsultado(true, Moneda.COP, new BigDecimal("1000000"))));
    }

    @Test
    @DisplayName("CA-19: rechaza las pendientes del producto; las aprobadas y las de otros productos no cambian")
    void rechazaPendientes() {
        Solicitud pendiente = crear(MARTA, "CDT-001");
        Solicitud aprobada = servicio.aprobar(crear(LUISA, "CDT-001").id());
        Solicitud deOtroProducto = crear(MARTA, "AHO-001");

        enviar(desactivado("CDT-001"));

        esperarRechazo(pendiente);
        assertThat(servicio.consultar(pendiente.id()).motivoRechazo()).isEqualTo("Producto desactivado");
        assertThat(servicio.consultar(aprobada.id())).isEqualTo(aprobada);
        assertThat(servicio.consultar(deOtroProducto.id())).isEqualTo(deOtroProducto);
    }

    @Test
    @DisplayName("CA-20: si el mismo evento llega dos veces, el resultado no cambia")
    void eventoRepetido() {
        Solicitud pendiente = crear(MARTA, "CDT-001");
        enviar(desactivado("CDT-001"));
        esperarRechazo(pendiente);
        Solicitud trasElPrimero = servicio.consultar(pendiente.id());

        enviar(desactivado("CDT-001"));
        procesarTodo();

        assertThat(servicio.consultar(pendiente.id())).isEqualTo(trasElPrimero);
    }

    @ParameterizedTest
    @ValueSource(strings = {"esto no es JSON", "{}", "{\"codigoProducto\": \" \"}"})
    @DisplayName("Un mensaje inválido va a la cola de fallidos y no bloquea a los siguientes")
    void mensajeInvalido(String cuerpo) {
        Solicitud pendiente = crear(MARTA, "CDT-001");

        enviar(cuerpo);
        enviar(desactivado("CDT-001"));

        Message fallido = mensajes.receive("solicitudes.producto-desactivado.dlq", 10_000);
        assertThat(fallido).isNotNull();
        assertThat(new String(fallido.getBody(), StandardCharsets.UTF_8)).isEqualTo(cuerpo);
        esperarRechazo(pendiente);
    }

    @Test
    @DisplayName("Si la base de datos falla por un momento, se reintenta y el evento no se pierde")
    void reintenta() {
        Solicitud pendiente = crear(MARTA, "CDT-001");
        var sinConexion = new DataAccessResourceFailureException("sin conexión");
        doThrow(sinConexion).doThrow(sinConexion).doCallRealMethod()
                .when(repositorio).rechazarPendientes(anyString(), anyString(), any());

        enviar(desactivado("CDT-001"));

        esperarRechazo(pendiente);
    }

    private Solicitud crear(String documento, String codigoProducto) {
        Solicitud solicitud = servicio.crear(documento, codigoProducto, new BigDecimal("1500000.00"), Moneda.COP);
        assertThat(solicitud.estado()).isEqualTo(EstadoSolicitud.PENDIENTE);
        return solicitud;
    }

    private static String desactivado(String codigoProducto) {
        return """
                {"eventoId": "0d9f5b1e-3c1a-4a55-8f0e-0b7c2f4f9c11", "codigoProducto": "%s",
                 "ocurridoEn": "2026-12-19T15:04:05Z"}
                """.formatted(codigoProducto);
    }

    private void enviar(String cuerpo) {
        mensajes.send("productos.eventos", "producto.desactivado", MessageBuilder
                .withBody(cuerpo.getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .build());
    }

    private void esperarRechazo(Solicitud solicitud) {
        await().atMost(10, SECONDS).untilAsserted(() ->
                assertThat(servicio.consultar(solicitud.id()).estado()).isEqualTo(EstadoSolicitud.RECHAZADA));
    }

    /** Los mensajes se procesan en orden: cuando se rechaza esta, los anteriores ya pasaron. */
    private void procesarTodo() {
        Solicitud ultima = crear(LUISA, "ULTIMO");
        enviar(desactivado("ULTIMO"));
        esperarRechazo(ultima);
    }
}

package com.banco.productos.infraestructura.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.banco.productos.aplicacion.DatosProducto;
import com.banco.productos.aplicacion.ServicioProductos;
import com.banco.productos.dominio.EstadoProducto;
import com.banco.productos.dominio.Moneda;
import com.banco.productos.dominio.Producto;
import com.banco.productos.dominio.TipoProducto;
import com.banco.productos.dominio.excepciones.EventoNoPublicadoException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Binding.DestinationType;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Desactiva productos con PostgreSQL y RabbitMQ reales, y lee el mensaje como lo haría otro servicio. */
@SpringBootTest
@Testcontainers
class EventoDesactivacionTest {

    private static final String COLA = "cola-de-la-prueba";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:4.4.2-management");

    @Autowired
    private ServicioProductos servicio;

    @Autowired
    private RabbitTemplate mensajes;

    @Autowired
    private AmqpAdmin administrador;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate sql;

    @BeforeEach
    void empezarConUnProductoActivoYLaColaVacia() {
        sql.update("DELETE FROM productos");
        servicio.registrar("CDT-001", new DatosProducto("CDT 180 días", TipoProducto.CDT, null,
                new BigDecimal("9.50"), new BigDecimal("1000000.00"), Moneda.COP), EstadoProducto.ACTIVO);
        administrador.declareQueue(new Queue(COLA));
        administrador.declareBinding(new Binding(
                COLA, DestinationType.QUEUE, "productos.eventos", "producto.desactivado", null));
        administrador.purgeQueue(COLA);
    }

    @Test
    @DisplayName("CA-19: al desactivar llega un mensaje con el JSON acordado")
    void publica() throws Exception {
        servicio.desactivar("CDT-001");

        Producto inactivo = servicio.consultar("CDT-001");
        Message mensaje = mensajes.receive(COLA, 5000);
        assertThat(mensaje).isNotNull();
        JsonNode evento = json.readTree(mensaje.getBody());
        assertThat(evento.fieldNames()).toIterable()
                .containsExactlyInAnyOrder("eventoId", "codigoProducto", "ocurridoEn");
        assertThat(UUID.fromString(evento.get("eventoId").asText())).isNotNull();
        assertThat(evento.get("codigoProducto").asText()).isEqualTo("CDT-001");
        assertThat(Instant.parse(evento.get("ocurridoEn").asText())).isEqualTo(inactivo.actualizadoEn());
        assertThat(inactivo.estaActivo()).isFalse();
    }

    @Test
    @DisplayName("Desactivar dos veces envía un solo mensaje")
    void publicaUnaVez() {
        servicio.desactivar("CDT-001");
        servicio.desactivar("CDT-001");

        assertThat(mensajes.receive(COLA, 5000)).isNotNull();
        assertThat(mensajes.receive(COLA, 500)).isNull();
    }

    @Test
    @Timeout(8)
    @DisplayName("CA-21: si RabbitMQ no confirma a tiempo, el producto sigue activo")
    void rabbitCongelado() {
        rabbit.getDockerClient().pauseContainerCmd(rabbit.getContainerId()).exec();
        try {
            assertThatThrownBy(() -> servicio.desactivar("CDT-001")).isInstanceOf(EventoNoPublicadoException.class);
        } finally {
            rabbit.getDockerClient().unpauseContainerCmd(rabbit.getContainerId()).exec();
        }

        assertThat(servicio.consultar("CDT-001").estaActivo()).isTrue();
    }
}

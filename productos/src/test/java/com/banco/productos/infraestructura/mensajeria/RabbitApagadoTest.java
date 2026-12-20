package com.banco.productos.infraestructura.mensajeria;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** El servicio arranca y atiende sin RabbitMQ: en el puerto 1 no contesta nadie. */
@SpringBootTest(properties = "spring.rabbitmq.port=1")
@AutoConfigureMockMvc
@Testcontainers
class RabbitApagadoTest {

    private static final String RUTA = "/api/v1/productos";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    private MockMvc http;

    @Test
    @DisplayName("CA-21: con RabbitMQ apagado responde 503 y el producto sigue activo")
    void desactivaSinRabbit() throws Exception {
        http.perform(post(RUTA).contentType(APPLICATION_JSON).content("""
                {"codigo": "CDT-001", "nombre": "CDT 180 días", "tipo": "CDT", "tasaInteresAnual": 9.5,
                 "montoMinimoApertura": 1000000, "moneda": "COP", "estado": "ACTIVO"}
                """)).andExpect(status().isCreated());

        http.perform(post(RUTA + "/CDT-001/desactivar"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentType(APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail")
                        .value("No pudimos desactivar el producto en este momento. Intente de nuevo en unos minutos."));

        http.perform(get(RUTA + "/CDT-001")).andExpect(jsonPath("$.estado").value("ACTIVO"));
    }
}

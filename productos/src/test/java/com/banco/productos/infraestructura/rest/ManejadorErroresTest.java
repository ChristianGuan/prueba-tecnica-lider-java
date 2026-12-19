package com.banco.productos.infraestructura.rest;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.banco.productos.aplicacion.ServicioProductos;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.CannotCreateTransactionException;

/** Fallos difíciles de provocar de verdad: se simulan con Mockito para comprobar qué recibe el cliente. */
@WebMvcTest(ProductosController.class)
class ManejadorErroresTest {

    @Autowired
    private MockMvc http;

    @MockitoBean
    private ServicioProductos servicio;

    @Test
    @DisplayName("Base de datos caída: responde 503")
    void baseDeDatosCaida() throws Exception {
        when(servicio.consultar("CDT-001")).thenThrow(new CannotCreateTransactionException("sin conexión"));

        http.perform(get("/api/v1/productos/CDT-001")).andExpect(status().isServiceUnavailable());
    }

    @Test
    @DisplayName("Error inesperado: responde 500 sin mostrar el detalle interno")
    void errorInesperado() throws Exception {
        when(servicio.consultar("CDT-001")).thenThrow(new IllegalStateException("clave=secreta"));

        http.perform(get("/api/v1/productos/CDT-001"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.title").value("Error interno"))
                .andExpect(content().string(not(containsString("secreta"))));
    }
}

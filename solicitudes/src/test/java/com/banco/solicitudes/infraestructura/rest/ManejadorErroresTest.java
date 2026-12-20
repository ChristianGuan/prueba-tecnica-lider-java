package com.banco.solicitudes.infraestructura.rest;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.banco.solicitudes.aplicacion.ServicioSolicitudes;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.CannotCreateTransactionException;

/** Fallos difíciles de provocar de verdad: se simulan con Mockito para comprobar qué recibe el cliente. */
@WebMvcTest(SolicitudesController.class)
class ManejadorErroresTest {

    @Autowired
    private MockMvc http;

    @MockitoBean
    private ServicioSolicitudes servicio;

    @Test
    @DisplayName("Base de datos caída: responde 503")
    void baseDeDatosCaida() throws Exception {
        responderA(new CannotCreateTransactionException("sin conexión")).andExpect(status().isServiceUnavailable());
    }

    @Test
    @DisplayName("Dos cambios a la vez: responde 409")
    void cambioSimultaneo() throws Exception {
        responderA(new OptimisticLockingFailureException("versión vieja")).andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Error inesperado: responde 500 sin mostrar el detalle interno")
    void errorInesperado() throws Exception {
        responderA(new IllegalStateException("clave=secreta"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.title").value("Error interno"))
                .andExpect(content().string(not(containsString("secreta"))));
    }

    private ResultActions responderA(RuntimeException error) throws Exception {
        when(servicio.listarPorCliente("1")).thenThrow(error);
        return http.perform(get("/api/v1/solicitudes").param("documentoCliente", "1"));
    }
}

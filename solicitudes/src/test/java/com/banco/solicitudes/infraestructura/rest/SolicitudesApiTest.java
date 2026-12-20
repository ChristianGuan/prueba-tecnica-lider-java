package com.banco.solicitudes.infraestructura.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import com.banco.solicitudes.aplicacion.puertos.CatalogoProductos;
import com.banco.solicitudes.dominio.Moneda;
import com.banco.solicitudes.dominio.ProductoConsultado;
import com.banco.solicitudes.dominio.excepciones.ProductosNoDisponibleException;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Recorre el servicio completo con PostgreSQL real. Solo las respuestas de productos son simuladas.
 * No escucha eventos: eso se prueba en EventoProductoDesactivadoTest.
 */
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.auto-startup=false")
@AutoConfigureMockMvc
@Testcontainers
class SolicitudesApiTest {

    private static final String RUTA = "/api/v1/solicitudes";
    private static final String MARTA = "1020304050";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    private MockMvc http;

    @Autowired
    private JdbcTemplate sql;

    @MockitoBean
    private CatalogoProductos catalogo;

    @BeforeEach
    void empezarSinSolicitudes() {
        sql.update("DELETE FROM solicitudes");
        productoEsta(true);
    }

    @Test
    @DisplayName("CA-10: crea una solicitud pendiente y se puede consultar por su identificador")
    void crea() throws Exception {
        ResultActions creada = crear(MARTA, "CDT-001", "1500000", "COP")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.motivoRechazo").isEmpty());
        String id = idDe(creada);
        creada.andExpect(header().string("Location", endsWith(RUTA + "/" + id)));

        http.perform(get(RUTA + "/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentoCliente").value(MARTA))
                .andExpect(jsonPath("$.codigoProducto").value("CDT-001"))
                .andExpect(jsonPath("$.montoInicial").value(1500000.0))
                .andExpect(jsonPath("$.moneda").value("COP"))
                .andExpect(jsonPath("$.creadaEn", not(emptyOrNullString())));
    }

    @ParameterizedTest(name = "monto {0} {1}: {2}")
    @CsvSource({
            "999999.99, COP, El monto inicial no cubre el monto mínimo de apertura",
            "1500000,   USD, La moneda no coincide con la del producto"})
    @DisplayName("CA-12: guarda la solicitud rechazada con su motivo y responde 201")
    void creaRechazada(String monto, String moneda, String motivo) throws Exception {
        crear(MARTA, "CDT-001", monto, moneda)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("RECHAZADA"))
                .andExpect(jsonPath("$.motivoRechazo").value(motivo));

        assertThat(cuantasHay("RECHAZADA")).isEqualTo(1);
    }

    @Test
    @DisplayName("CA-12: rechaza si el producto está inactivo o no existe")
    void creaRechazadaPorElProducto() throws Exception {
        productoEsta(false);
        crear(MARTA, "CDT-001", "1500000", "COP")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.motivoRechazo").value("El producto está inactivo"));

        when(catalogo.consultar("CDT-001")).thenReturn(Optional.empty());
        crear(MARTA, "CDT-001", "1500000", "COP")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.motivoRechazo").value("El producto no existe"));
    }

    @Test
    @DisplayName("CA-13: si productos no responde, contesta 503 y no guarda nada")
    void creaSinProductos() throws Exception {
        productosNoResponde();

        crear(MARTA, "CDT-001", "1500000", "COP")
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentType(APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail", containsString("Intente de nuevo en unos minutos")));

        listar(MARTA).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    @DisplayName("CA-14: una segunda pendiente del mismo producto responde 409 y no se guarda")
    void creaRepetida() throws Exception {
        crear(MARTA, "CDT-001", "1500000", "COP").andExpect(status().isCreated());

        crear(MARTA, "CDT-001", "2000000", "COP")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("El cliente ya tiene una solicitud pendiente del producto CDT-001"));

        assertThat(cuantasHay("PENDIENTE")).isEqualTo(1);
    }

    @Test
    @DisplayName("CA-15: dos peticiones iguales a la vez, una responde 201 y la otra 409")
    void creaSimultaneas() {
        // Las dos esperan aquí: ya comprobaron que no hay una pendiente y todavía no han guardado.
        CyclicBarrier ambasListas = new CyclicBarrier(2);
        when(catalogo.consultar("CDT-001")).thenAnswer(consulta -> {
            ambasListas.await(5, TimeUnit.SECONDS);
            return producto(true);
        });

        List<CompletableFuture<Integer>> peticiones = Stream.of(1, 2)
                .map(n -> CompletableFuture.supplyAsync(this::codigoHttpAlCrear)).toList();

        assertThat(peticiones).extracting(CompletableFuture::join).containsExactlyInAnyOrder(201, 409);
        assertThat(cuantasHay("PENDIENTE")).isEqualTo(1);
    }

    @Test
    @DisplayName("CA-16 y CA-17: aprueba una pendiente una sola vez")
    void aprueba() throws Exception {
        String id = idDe(crear(MARTA, "CDT-001", "1500000", "COP"));

        aprobar(id).andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("APROBADA"));
        aprobar(id).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("no se puede aprobar porque está APROBADA")));

        estadoDe(id).andExpect(jsonPath("$.estado").value("APROBADA"));
    }

    @Test
    @DisplayName("CA-17: una rechazada no se puede aprobar")
    void noApruebaRechazada() throws Exception {
        String id = idDe(crear(MARTA, "CDT-001", "1", "COP"));

        aprobar(id).andExpect(status().isConflict());

        estadoDe(id).andExpect(jsonPath("$.estado").value("RECHAZADA"));
    }

    @Test
    @DisplayName("CA-18: si productos no responde, no aprueba y sigue pendiente")
    void apruebaSinProductos() throws Exception {
        String id = idDe(crear(MARTA, "CDT-001", "1500000", "COP"));
        productosNoResponde();

        aprobar(id).andExpect(status().isServiceUnavailable());

        estadoDe(id).andExpect(jsonPath("$.estado").value("PENDIENTE"));
    }

    @Test
    @DisplayName("Si el producto se desactivó, aprobar responde 409 y la solicitud queda rechazada")
    void apruebaConProductoDesactivado() throws Exception {
        String id = idDe(crear(MARTA, "CDT-001", "1500000", "COP"));
        productoEsta(false);

        aprobar(id).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("CDT-001 ya no está activo")));

        estadoDe(id).andExpect(jsonPath("$.estado").value("RECHAZADA"))
                .andExpect(jsonPath("$.motivoRechazo").value("Producto desactivado"));
    }

    @Test
    @DisplayName("Si el evento la rechaza mientras se aprueba, gana el rechazo")
    void rechazoDuranteLaAprobacion() throws Exception {
        String id = idDe(crear(MARTA, "CDT-001", "1500000", "COP"));
        when(catalogo.consultar("CDT-001")).thenAnswer(consulta -> {
            sql.update("""
                    UPDATE solicitudes
                    SET estado = 'RECHAZADA', motivo_rechazo = 'Producto desactivado', version = version + 1
                    """);
            return producto(true);   // productos había respondido "activo" justo antes
        });

        aprobar(id).andExpect(status().isConflict());

        estadoDe(id).andExpect(jsonPath("$.estado").value("RECHAZADA"));
    }

    @Test
    @DisplayName("Lista solo las del cliente, la más reciente primero")
    void lista() throws Exception {
        crear(MARTA, "CDT-001", "1500000", "COP");
        crear(MARTA, "CDT-002", "1500000", "COP");
        crear("5060708090", "CDT-001", "1500000", "COP");

        listar(MARTA).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].codigoProducto", contains("CDT-002", "CDT-001")));
        listar("999").andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    @DisplayName("Un identificador que no existe responde 404 y uno mal escrito responde 400")
    void identificadorInvalido() throws Exception {
        String inexistente = "5f0c7c1e-6a52-4c2f-9a43-2f1f5f6f8a10";

        estadoDe(inexistente).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail", containsString(inexistente)));
        aprobar(inexistente).andExpect(status().isNotFound());
        estadoDe("123").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores.id").exists());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "documentoCliente | {\"codigoProducto\": \"CDT-001\", \"montoInicial\": 1, \"moneda\": \"COP\"}",
            "codigoProducto   | {\"documentoCliente\": \"1\", \"codigoProducto\": \" \", \"montoInicial\": 1, \"moneda\": \"COP\"}",
            "montoInicial     | {\"documentoCliente\": \"1\", \"codigoProducto\": \"CDT-001\", \"montoInicial\": -1, \"moneda\": \"COP\"}",
            "montoInicial     | {\"documentoCliente\": \"1\", \"codigoProducto\": \"CDT-001\", \"montoInicial\": 1.234, \"moneda\": \"COP\"}",
            "moneda           | {\"documentoCliente\": \"1\", \"codigoProducto\": \"CDT-001\", \"montoInicial\": 1, \"moneda\": \"EUR\"}"})
    @DisplayName("RNF-4: un dato inválido responde 400, indica el campo y no guarda nada")
    void datosInvalidos(String campo, String cuerpo) throws Exception {
        http.perform(post(RUTA).contentType(APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores." + campo, not(emptyOrNullString())));

        assertThat(sql.queryForObject("SELECT count(*) FROM solicitudes", Integer.class)).isZero();
    }

    @Test
    @DisplayName("Listar sin documento, o con uno vacío, responde 400")
    void listarSinDocumento() throws Exception {
        http.perform(get(RUTA)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.documentoCliente").value("es obligatorio"));
        listar(" ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.documentoCliente", not(emptyOrNullString())));
    }

    private void productoEsta(boolean activo) {
        reset(catalogo);
        when(catalogo.consultar(anyString())).thenReturn(producto(activo));
    }

    private void productosNoResponde() {
        when(catalogo.consultar("CDT-001"))
                .thenThrow(new ProductosNoDisponibleException(new RuntimeException("conexión rechazada")));
    }

    /** CDT en pesos con un mínimo de un millón. */
    private static Optional<ProductoConsultado> producto(boolean activo) {
        return Optional.of(new ProductoConsultado(activo, Moneda.COP, new BigDecimal("1000000")));
    }

    private ResultActions crear(String documento, String codigo, String monto, String moneda) throws Exception {
        return http.perform(post(RUTA).contentType(APPLICATION_JSON).content("""
                {"documentoCliente": "%s", "codigoProducto": "%s", "montoInicial": %s, "moneda": "%s"}
                """.formatted(documento, codigo, monto, moneda)));
    }

    private int codigoHttpAlCrear() {
        try {
            return crear(MARTA, "CDT-001", "1500000", "COP").andReturn().getResponse().getStatus();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private ResultActions aprobar(String id) throws Exception {
        return http.perform(post(RUTA + "/" + id + "/aprobar"));
    }

    private ResultActions estadoDe(String id) throws Exception {
        return http.perform(get(RUTA + "/" + id));
    }

    private ResultActions listar(String documento) throws Exception {
        return http.perform(get(RUTA).param("documentoCliente", documento));
    }

    private static String idDe(ResultActions respuesta) throws Exception {
        return JsonPath.read(respuesta.andReturn().getResponse().getContentAsString(), "$.id");
    }

    private Integer cuantasHay(String estado) {
        return sql.queryForObject("SELECT count(*) FROM solicitudes WHERE estado = ?", Integer.class, estado);
    }
}

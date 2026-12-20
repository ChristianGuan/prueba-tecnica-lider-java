package com.banco.productos.infraestructura.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import com.banco.productos.aplicacion.puertos.RepositorioProductos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Recorre el servicio completo: petición HTTP, casos de uso, reglas, PostgreSQL y RabbitMQ reales. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ProductosApiTest {

    private static final String RUTA = "/api/v1/productos";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:4.4.2-management");

    @Autowired
    private MockMvc http;

    @Autowired
    private JdbcTemplate sql;

    /** El repositorio real; una prueba se cuela entre su lectura y su escritura. */
    @MockitoSpyBean
    private RepositorioProductos repositorio;

    @BeforeEach
    void empezarSinProductos() {
        sql.update("DELETE FROM productos");
    }

    @Test
    @DisplayName("CA-01: registra un producto, responde 201 y se puede consultar por su código")
    void registra() throws Exception {
        registrar(cuerpo("CDT-001", "CDT", "9.5", "COP", "ACTIVO"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith(RUTA + "/CDT-001")))
                .andExpect(jsonPath("$.codigo").value("CDT-001"))
                .andExpect(jsonPath("$.creadoEn", not(emptyOrNullString())))
                .andExpect(jsonPath("$.actualizadoEn", not(emptyOrNullString())));

        http.perform(get(RUTA + "/CDT-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Producto CDT-001"))
                .andExpect(jsonPath("$.tipo").value("CDT"))
                .andExpect(jsonPath("$.descripcion").value("Descripción"))
                .andExpect(jsonPath("$.tasaInteresAnual").value(9.5))
                .andExpect(jsonPath("$.montoMinimoApertura").value(1000000.0))
                .andExpect(jsonPath("$.moneda").value("COP"))
                .andExpect(jsonPath("$.estado").value("ACTIVO"));
    }

    @Test
    @DisplayName("Consultar un código que no existe responde 404")
    void consultaInexistente() throws Exception {
        http.perform(get(RUTA + "/NO-EXISTE"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("No existe un producto con el código NO-EXISTE"));
    }

    @Test
    @DisplayName("CA-02: un código repetido responde 409 y sigue habiendo un solo producto")
    void codigoRepetido() throws Exception {
        registrar(cuerpo("CDT-001", "CDT", "9.5", "COP", "ACTIVO")).andExpect(status().isCreated());

        registrar(cuerpo("CDT-001", "CDT", "8.0", "COP", "ACTIVO"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ya existe un producto con el código CDT-001"));

        assertThat(cuantosHay()).isEqualTo(1);
    }

    @Test
    @DisplayName("CA-02: de dos registros simultáneos del mismo código, uno responde 201 y el otro 409")
    void codigoRepetidoSimultaneo() {
        List<CompletableFuture<Integer>> peticiones = Stream.of("9.5", "8.0")
                .map(tasa -> CompletableFuture.supplyAsync(
                        () -> codigoHttpAlRegistrar(cuerpo("CDT-001", "CDT", tasa, "COP", "ACTIVO"))))
                .toList();

        assertThat(peticiones.stream().map(CompletableFuture::join)).containsExactlyInAnyOrder(201, 409);
        assertThat(cuantosHay()).isEqualTo(1);
    }

    @ParameterizedTest(name = "tasa {0}")
    @ValueSource(strings = {"0", "100"})
    @DisplayName("CA-03: las tasas de 0 y de 100 son válidas")
    void tasasEnElLimite(String tasa) throws Exception {
        registrar(cuerpo("CDT-001", "CDT", tasa, "COP", "ACTIVO")).andExpect(status().isCreated());
    }

    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource({
            "tasaInteresAnual, -0.01", "tasaInteresAnual, 100.01", "tasaInteresAnual, 9.555",
            "montoMinimoApertura, -1", "montoMinimoApertura, null", "tipo, null", "tipo, '\"HIPOTECA\"'",
            "moneda, '\"EUR\"'", "codigo, '\" \"'", "codigo, '\"CODIGO-DE-MAS-DE-20-CARACTERES\"'"})
    @DisplayName("CA-04: un dato inválido responde 400 e indica el campo")
    void datoInvalido(String campo, String valor) throws Exception {
        String valido = cuerpo("CDT-001", "CDT", "9.5", "COP", "ACTIVO");
        String invalido = valido.replaceFirst("\"" + campo + "\": [^,\n]+", "\"" + campo + "\": " + valor);

        registrar(invalido)
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errores." + campo, not(emptyOrNullString())));

        assertThat(cuantosHay()).isZero();
    }

    @Test
    @DisplayName("Un cuerpo que no es JSON responde 400")
    void cuerpoIlegible() throws Exception {
        registrar("esto no es json")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El cuerpo no es un JSON válido"));
    }

    @Test
    @DisplayName("CA-05: un crédito de consumo en USD responde 422")
    void creditoEnDolares() throws Exception {
        registrar(cuerpo("CRE-001", "CREDITO_CONSUMO", "20", "USD", "ACTIVO"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("En USD solo se permiten cuentas de ahorros o CDT"));

        assertThat(cuantosHay()).isZero();
    }

    @Test
    @DisplayName("Actualizar cambia los datos, pero nunca el código")
    void actualiza() throws Exception {
        registrar(cuerpo("CDT-001", "CDT", "9.5", "COP", "ACTIVO"));

        actualizar("CDT-001", cuerpo("OTRO-CODIGO", "CDT", "10.25", "USD", "ACTIVO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value("CDT-001"))
                .andExpect(jsonPath("$.tasaInteresAnual").value(10.25))
                .andExpect(jsonPath("$.moneda").value("USD"));

        http.perform(get(RUTA + "/OTRO-CODIGO")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("CA-06: pasar un CDT a tarjeta de crédito en USD responde 422 y no cambia nada")
    void actualizaConReglaIncumplida() throws Exception {
        registrar(cuerpo("CDT-001", "CDT", "9.5", "COP", "ACTIVO"));

        actualizar("CDT-001", cuerpo("CDT-001", "TARJETA_CREDITO", "20", "USD", "ACTIVO"))
                .andExpect(status().isUnprocessableEntity());

        http.perform(get(RUTA + "/CDT-001"))
                .andExpect(jsonPath("$.tipo").value("CDT"))
                .andExpect(jsonPath("$.moneda").value("COP"));
    }

    @Test
    @DisplayName("CA-07: un producto inactivo no se actualiza: responde 409 y no cambia")
    void actualizaInactivo() throws Exception {
        registrar(cuerpo("CDT-001", "CDT", "9.5", "COP", "INACTIVO"));

        actualizar("CDT-001", cuerpo("CDT-001", "CDT", "10", "COP", "ACTIVO"))
                .andExpect(status().isConflict());

        http.perform(get(RUTA + "/CDT-001")).andExpect(jsonPath("$.tasaInteresAnual").value(9.5));
    }

    @Test
    @DisplayName("CA-08: un producto desactivado sale del listado, pero sigue existiendo")
    void desactiva() throws Exception {
        registrar(cuerpo("CDT-001", "CDT", "9.5", "COP", "ACTIVO"));
        registrar(cuerpo("CDT-002", "CDT", "9.5", "COP", "ACTIVO"));

        desactivar("CDT-001").andExpect(status().isNoContent());
        desactivar("CDT-001").andExpect(status().isNoContent());
        desactivar("NO-EXISTE").andExpect(status().isNotFound());

        listar("").andExpect(jsonPath("$.elementos[*].codigo", contains("CDT-002")));
        listar("?estado=INACTIVO").andExpect(jsonPath("$.elementos[*].codigo", contains("CDT-001")));
        http.perform(get(RUTA + "/CDT-001")).andExpect(jsonPath("$.estado").value("INACTIVO"));
    }

    @Test
    @DisplayName("CA-09: lista por tipo y rango de tasa, por páginas")
    void lista() throws Exception {
        registrar(cuerpo("AHO-001", "CUENTA_AHORROS", "9", "COP", "ACTIVO"));
        registrar(cuerpo("CDT-001", "CDT", "7.99", "COP", "ACTIVO"));
        registrar(cuerpo("CDT-002", "CDT", "8", "COP", "ACTIVO"));
        registrar(cuerpo("CDT-003", "CDT", "9", "COP", "ACTIVO"));
        registrar(cuerpo("CDT-004", "CDT", "10", "COP", "ACTIVO"));

        listar("?tipo=CDT&tasaMin=8&tasaMax=10&page=1&size=2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elementos[*].codigo", contains("CDT-004")))
                .andExpect(jsonPath("$.numero").value(1))
                .andExpect(jsonPath("$.tamano").value(2))
                .andExpect(jsonPath("$.total").value(3));
    }

    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource({"page, -1", "size, 0", "size, 101", "tipo, HIPOTECA", "tasaMin, abc"})
    @DisplayName("Un filtro inválido responde 400 e indica cuál")
    void filtroInvalido(String filtro, String valor) throws Exception {
        listar("?" + filtro + "=" + valor)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores." + filtro, not(emptyOrNullString())));
    }

    @Test
    @DisplayName("Si otra persona cambia el producto mientras se actualiza, responde 409 y no borra su cambio")
    void cambiosSimultaneos() throws Exception {
        registrar(cuerpo("CDT-001", "CDT", "9.5", "COP", "ACTIVO"));
        // Justo después de que el servicio lee el producto, otra conexión lo cambia.
        doAnswer(lectura -> {
            Object leido = lectura.callRealMethod();
            CompletableFuture.runAsync(() -> sql.update(
                    "UPDATE productos SET tasa_interes_anual = 11, version = version + 1")).join();
            return leido;
        }).doCallRealMethod().when(repositorio).buscarPorCodigo("CDT-001");

        actualizar("CDT-001", cuerpo("CDT-001", "CDT", "8", "COP", "ACTIVO"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", startsWith("Otra persona cambió el producto")));

        http.perform(get(RUTA + "/CDT-001")).andExpect(jsonPath("$.tasaInteresAnual").value(11.0));
    }

    private ResultActions registrar(String cuerpo) throws Exception {
        return http.perform(post(RUTA).contentType(APPLICATION_JSON).content(cuerpo));
    }

    private ResultActions actualizar(String codigo, String cuerpo) throws Exception {
        return http.perform(put(RUTA + "/" + codigo).contentType(APPLICATION_JSON).content(cuerpo));
    }

    private ResultActions desactivar(String codigo) throws Exception {
        return http.perform(post(RUTA + "/" + codigo + "/desactivar"));
    }

    private ResultActions listar(String filtros) throws Exception {
        return http.perform(get(RUTA + filtros));
    }

    private int codigoHttpAlRegistrar(String cuerpo) {
        try {
            return registrar(cuerpo).andReturn().getResponse().getStatus();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Integer cuantosHay() {
        return sql.queryForObject("SELECT count(*) FROM productos", Integer.class);
    }

    private static String cuerpo(String codigo, String tipo, String tasa, String moneda, String estado) {
        return """
                {
                  "codigo": "%s",
                  "nombre": "Producto %s",
                  "tipo": "%s",
                  "descripcion": "Descripción",
                  "tasaInteresAnual": %s,
                  "montoMinimoApertura": 1000000,
                  "moneda": "%s",
                  "estado": "%s"
                }
                """.formatted(codigo, codigo, tipo, tasa, moneda, estado);
    }
}

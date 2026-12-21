# Catálogo de productos financieros

[![Pruebas](https://github.com/ChristianGuan/prueba-tecnica-lider-java/actions/workflows/pruebas.yml/badge.svg)](https://github.com/ChristianGuan/prueba-tecnica-lider-java/actions/workflows/pruebas.yml)

Dos microservicios en Java 21 y Spring Boot 3. **Productos** administra el catálogo del banco. **Solicitudes** recibe las solicitudes de apertura de los clientes.

Para instalarlo solo hacen falta Git y Docker: vaya a [Instalación](#3-instalación).

## 1. La solución y sus decisiones

Los dos servicios se comunican de dos formas:

- **REST:** al crear una solicitud, solicitudes pregunta a productos si el producto existe, está activo, usa la misma moneda y cuál es su monto mínimo. Vuelve a preguntar al aprobarla.
- **Evento con RabbitMQ:** al desactivar un producto, productos publica un aviso. Solicitudes lo recibe y rechaza las solicitudes pendientes de ese producto.

| Decisión | Por qué |
|---|---|
| [Una base de datos por servicio](docs/adr/0001-dos-microservicios-con-base-propia.md) | Si una falla, el otro servicio sigue. Ninguno lee las tablas del otro |
| [Arquitectura hexagonal](docs/adr/0002-arquitectura-hexagonal.md) | Las reglas del banco se prueban sin base de datos, sin RabbitMQ y sin el otro servicio |
| [RestClient](docs/adr/0003-rest-sincrono-con-restclient.md) para la llamada directa | Ya viene con Spring MVC. WebClient y OpenFeign agregan dependencias para una sola llamada |
| [Si productos no responde, 503](docs/adr/0003-rest-sincrono-con-restclient.md) | No se guarda ni se aprueba nada, y el cliente sabe que debe intentar más tarde |
| [RabbitMQ y no Kafka](docs/adr/0004-rabbitmq-para-eventos.md) | Es un solo evento, de bajo volumen, que no hace falta releer. Los reintentos y la cola de fallidos requieren poca configuración |
| [Publicar el evento antes de confirmar el cambio](docs/adr/0005-publicar-antes-de-confirmar.md) | Si RabbitMQ no responde, el producto sigue activo y se contesta 503. Así no queda un producto inactivo con solicitudes pendientes que nadie rechazó |
| [Consumidor que tolera repetidos](docs/adr/0006-consumidor-idempotente-y-cola-de-fallidos.md) | RabbitMQ puede entregar un mensaje dos veces. El segundo no encuentra solicitudes pendientes y no cambia nada |
| [Java 21 y Spring Boot 3.5](docs/adr/0007-versiones.md) | Java con soporte de largo plazo y la última versión de Spring Boot 3 |

### Arquitectura

```mermaid
flowchart LR
    comercial([Área comercial])
    cliente([Cliente desde la app])
    asesor([Asesor])

    subgraph productos[Microservicio de productos]
        papi[API REST :8081]
        ppub[Publicador de eventos]
    end
    subgraph solicitudes[Microservicio de solicitudes]
        sapi[API REST :8082]
        scon[Consumidor de eventos]
    end

    pdb[(BD productos)]
    sdb[(BD solicitudes)]
    mq{{RabbitMQ}}
    dlq[[Cola de fallidos]]

    comercial --> papi
    cliente --> sapi
    asesor --> sapi
    sapi -- "REST: consultar producto" --> papi
    papi --> pdb
    papi --> ppub
    ppub -- "producto.desactivado" --> mq
    mq --> scon
    mq -. "tras agotar reintentos" .-> dlq
    sapi --> sdb
    scon --> sdb
```

### Modelo de datos

```mermaid
erDiagram
    PRODUCTOS {
        bigint id PK
        varchar codigo UK "no se modifica"
        varchar nombre
        varchar tipo
        varchar descripcion
        numeric tasa_interes_anual "entre 0 y 100"
        numeric monto_minimo_apertura "mayor o igual a 0"
        varchar moneda "COP o USD"
        varchar estado
        timestamptz creado_en
        timestamptz actualizado_en
        bigint version "bloqueo optimista"
    }
    SOLICITUDES {
        uuid id PK
        varchar documento_cliente
        varchar codigo_producto "referencia lógica, sin llave foránea"
        numeric monto_inicial
        varchar moneda
        varchar estado
        varchar motivo_rechazo
        timestamptz creada_en
        timestamptz actualizada_en
        bigint version "bloqueo optimista"
    }
    PRODUCTOS ||..o{ SOLICITUDES : "referencia entre bases distintas"
```

Cada tabla está en su propia base de datos. La línea punteada es una referencia por código, no una llave foránea.

### Secuencia: crear una solicitud

```mermaid
sequenceDiagram
    actor C as Cliente
    participant S as Solicitudes
    participant DS as BD solicitudes
    participant P as Productos

    C->>S: POST /api/v1/solicitudes
    S->>S: Validar formato
    S->>DS: ¿Tiene una pendiente de este producto?
    alt Ya tiene una pendiente
        S-->>C: 409 Conflict
    else No tiene
        S->>P: GET /api/v1/productos/{codigo}
        alt Productos no responde o falla
            S-->>C: 503, intente más tarde (no se guarda nada)
        else Responde 200 o 404
            S->>S: Aplicar reglas de negocio
            alt Cumple las reglas
                S->>DS: Guardar PENDIENTE
                S-->>C: 201, estado PENDIENTE
            else No cumple o el producto no existe
                S->>DS: Guardar RECHAZADA con el motivo
                S-->>C: 201, estado RECHAZADA
            end
        end
    end
```

### Más detalle

- [Arquitectura](docs/ARQUITECTURA.md): capas, estados, secuencia de la desactivación y qué pasa si algo falla.
- [Contratos](docs/CONTRATOS.md): las dos API, los errores y el evento.
- [Requisitos](docs/REQUISITOS.md): criterios de aceptación y su estado.

## 2. Requisitos previos

- Git.
- Docker con Compose v2. Probado con Docker 28.5 y Compose 2.40.
- Estos puertos libres: 8081, 8082, 5433, 5434, 5672 y 15672.

No hace falta Java ni Maven: los servicios se compilan dentro de Docker.

Los comandos de este documento son para una terminal bash o zsh. En Windows, use WSL.

## 3. Instalación

```bash
git clone https://github.com/ChristianGuan/prueba-tecnica-lider-java.git
cd prueba-tecnica-lider-java
cp .env.example .env
docker compose up -d --wait
```

El archivo `.env` funciona sin cambios. Si quiere usar otras claves, edítelo antes del último comando.

La primera vez se descargan las imágenes y las librerías, así que tarda unos minutos. El comando termina cuando los cinco contenedores están listos. Para comprobarlo:

```bash
docker compose ps
curl http://localhost:8081/api/v1/productos
```

`docker compose ps` debe mostrar los cinco como `healthy`. La consulta responde un catálogo vacío: `{"elementos":[],"numero":0,"tamano":20,"total":0}`.

| Para | Comando |
|---|---|
| Ver qué hace cada servicio | `docker compose logs -f productos solicitudes` |
| Aplicar un cambio en el código | `docker compose up -d --build --wait` |
| Apagar y conservar los datos | `docker compose down` |
| Apagar y borrar los datos | `docker compose down -v` |

Si algo falla:

- **`port is already allocated`:** otro programa usa ese puerto. Ciérrelo, o cambie el primer número del puerto en `compose.yaml`.
- **Un servicio no se conecta después de cambiar las claves:** la base de datos conserva las del primer arranque. Ejecute `docker compose down -v` y levántelo otra vez.

## 4. Direcciones y puertos

| Qué | Dirección |
|---|---|
| Productos | `http://localhost:8081/api/v1/productos` |
| Solicitudes | `http://localhost:8082/api/v1/solicitudes` |
| Swagger de productos | `http://localhost:8081/swagger-ui.html` |
| Swagger de solicitudes | `http://localhost:8082/swagger-ui.html` |
| Panel de RabbitMQ | `http://localhost:15672`, con el usuario y la clave de `.env` |
| Base de datos de productos | `localhost:5433` |
| Base de datos de solicitudes | `localhost:5434` |

La API no pide usuario: no se implementó seguridad.

## 5. Pruebas automáticas

Son 134: 62 en productos y 72 en solicitudes. Usan JUnit 5 y Mockito. Las de integración levantan PostgreSQL y RabbitMQ reales con Testcontainers, por eso Docker debe estar encendido.

Con Java 21 o superior y Maven 3.9:

```bash
(cd productos && mvn test)
(cd solicitudes && mvn test)
```

Sin instalar Java, dentro de Docker:

```bash
for servicio in productos solicitudes; do
  docker run --rm -v "$PWD/$servicio:/app" -w /app \
    -v maven-pruebas:/root/.m2 \
    -v /var/run/docker.sock:/var/run/docker.sock \
    --add-host host.docker.internal:host-gateway \
    -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal \
    maven:3.9-eclipse-temurin-21 mvn -B -ntp test
done
```

Cada ejecución debe terminar en `BUILD SUCCESS`. Los mensajes `ERROR` que aparecen antes son esperados: algunas pruebas apagan RabbitMQ o repiten un código a propósito.

Las pruebas que simulan la respuesta del otro microservicio están en [CatalogoProductosRestTest](solicitudes/src/test/java/com/banco/solicitudes/infraestructura/clienteproductos/CatalogoProductosRestTest.java): producto encontrado, inexistente, error, demora y servicio apagado.

### Cobertura

Cada ejecución genera un reporte de JaCoCo en `productos/target/site/jacoco/index.html` y `solicitudes/target/site/jacoco/index.html`. Las pruebas ejecutan el 98 % y el 97 % de las líneas. Es una guía para encontrar código sin probar, no una garantía de que no haya errores.

### Integración continua

Cada vez que se sube un cambio, [GitHub Actions](.github/workflows/pruebas.yml) corre estas pruebas y repite la instalación del punto 3 en un equipo limpio. Los reportes de cobertura quedan adjuntos en cada ejecución.

## 6. Ejemplos de uso

### Con Swagger

Abra el [Swagger de productos](http://localhost:8081/swagger-ui.html) o el [de solicitudes](http://localhost:8082/swagger-ui.html), elija una operación y pulse **Try it out** y **Execute**.

### Con Postman

Importe [la colección](docs/postman/catalogo.postman_collection.json). Tiene 33 peticiones, con el resultado esperado en cada nombre. Empiece por la carpeta "1. Camino feliz" y envíelas en orden.

### Con curl

Este recorrido muestra las dos formas de comunicación. Registre un CDT:

```bash
curl -i http://localhost:8081/api/v1/productos \
  -H 'Content-Type: application/json' \
  -d '{"codigo":"CDT-001","nombre":"CDT 180 días","tipo":"CDT","descripcion":"Certificado de depósito","tasaInteresAnual":9.5,"montoMinimoApertura":1000000,"moneda":"COP","estado":"ACTIVO"}'
```

Solicítelo. Solicitudes consulta a productos por REST y la deja `PENDIENTE`:

```bash
curl -i http://localhost:8082/api/v1/solicitudes \
  -H 'Content-Type: application/json' \
  -d '{"documentoCliente":"1020304050","codigoProducto":"CDT-001","montoInicial":1500000,"moneda":"COP"}'
```

Desactive el CDT. Responde 204 y publica el evento:

```bash
curl -i -X POST http://localhost:8081/api/v1/productos/CDT-001/desactivar
```

Consulte las solicitudes del cliente. Ahora está `RECHAZADA`, con el motivo "Producto desactivado":

```bash
curl 'http://localhost:8082/api/v1/solicitudes?documentoCliente=1020304050'
```

Para aprobar una solicitud pendiente, use el `id` que devolvió al crearla: `POST /api/v1/solicitudes/{id}/aprobar`.

Para ver qué pasa cuando productos no responde, ejecute `docker compose stop productos` e intente crear otra solicitud: contesta 503 y no guarda nada. Vuelva a encenderlo con `docker compose start productos`.

## 7. Puntos adicionales implementados

| Punto | Estado |
|---|---|
| Arquitectura hexagonal | Completo, en los dos servicios |
| Consumidor que tolera el mismo evento dos veces | Completo. Además, 5 intentos y cola de fallidos |
| Resiliencia en la llamada entre servicios | Parcial: tiempo máximo de espera, 1 s para conectar y 2 s para leer. Sin reintentos ni circuit breaker |
| Pruebas de integración y cobertura | Completo: Testcontainers con PostgreSQL y RabbitMQ, y reporte de JaCoCo |
| Documentación con OpenAPI/Swagger | Completo, en los dos servicios |
| Integración continua | Completo: GitHub Actions corre las pruebas y la instalación |

## 8. Supuestos y mejoras

### Supuestos

- Una solicitud que no pasa las validaciones se guarda como rechazada y responde 201, porque el registro sí se creó.
- Si el cliente ya tiene una solicitud pendiente del mismo producto, la segunda responde 409 y no se guarda.
- Al aprobar se vuelve a consultar el producto. Si ya está inactivo, la solicitud se rechaza y responde 409.
- El listado de productos muestra solo los activos, salvo que se filtre por estado. La consulta por código también devuelve los inactivos, porque solicitudes necesita distinguirlos de los que no existen.
- Para la consulta rápida por código basta un índice único: el documento no da una cifra.

### Qué mejoraría con más tiempo

En orden de prioridad:

1. **Seguridad con JWT y roles:** un administrador gestiona productos y un asesor aprueba. Es obligatoria antes de producción.
2. **Outbox transaccional:** guardar el evento en la misma transacción que el cambio y publicarlo después. Permitiría desactivar productos con RabbitMQ caído. También resolvería un caso poco probable: que el evento salga y el cambio no se guarde.
3. **Alertas sobre la cola de fallidos:** un mensaje allí son solicitudes que nadie rechazó. Hoy hay que revisarla en el panel.
4. **Identificador de correlación:** seguir una operación en los logs de los dos servicios.
5. **Exigir que GitHub Actions pase antes de integrar a `main`:** hoy avisa, pero no bloquea. Se activa en las reglas de protección de la rama.
6. **Cobertura mínima:** que GitHub Actions falle si la cobertura baja de un límite, con la meta `check` de JaCoCo. Hoy el reporte solo informa.
7. **Circuit breaker y reintentos en la llamada a productos:** dejar de insistir mientras esté caído.
8. **Caché en la consulta por código:** cuando las mediciones muestren que el índice no alcanza.
9. **Reactivar productos:** una regla menciona la reactivación, pero no se pide la operación.
10. **Versión en el contrato del evento:** para cambiarlo sin romper a los consumidores.
11. **Formato estricto del código de producto:** por ejemplo, solo mayúsculas, números y guiones.
12. **Apagar Swagger en producción:** hoy está siempre encendido, para facilitar la revisión.
13. **Migrar a Spring Boot 4:** el soporte gratuito de la línea 3.5 terminó en junio de 2026.

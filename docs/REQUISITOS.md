# Análisis de requisitos

Fuente: documento "Prueba técnica: Líder Técnico Java". La columna "Fuente" indica la página.

## El negocio en un ejemplo

El área comercial registra "Cuenta Joven" (`AHO-001`): cuenta de ahorros en COP, con un mínimo de 50.000. Marta la solicita con 100.000 COP. El sistema comprueba que el producto existe, está activo, usa la misma moneda y que el monto alcanza. La solicitud queda pendiente.

Antes de que un asesor la revise, el banco retira Cuenta Joven del catálogo. La solicitud de Marta pasa sola a rechazada, con el motivo "producto desactivado". Si el asesor la hubiera aprobado antes, seguiría aprobada.

## Requisitos funcionales

| ID | Requisito | Fuente |
|---|---|---|
| RF-P1 | Registrar un producto con código, nombre, tipo, descripción, tasa, monto mínimo, moneda, estado y fechas | 1 |
| RF-P2 | Consultar un producto por código | 1 |
| RF-P3 | Listar con paginación y filtros por tipo, estado y rango de tasa | 1 |
| RF-P4 | Actualizar un producto | 1 |
| RF-P5 | Desactivar un producto sin borrarlo; deja de aparecer para los clientes | 2 |
| RF-P6 | Reactivar un producto. No figura en la lista, pero una regla lo da por existente | 2 |
| RF-S1 | Crear una solicitud: queda pendiente o rechazada con motivo | 2 |
| RF-S2 | Aprobar una solicitud pendiente | 2 |
| RF-S3 | Consultar una solicitud por identificador | 2 |
| RF-S4 | Listar las solicitudes de un cliente | 2 |
| RF-C1 | Validar por REST que el producto exista, esté activo, coincida la moneda y el monto cubra el mínimo | 2 |
| RF-C2 | Publicar un evento al desactivar y rechazar las solicitudes pendientes de ese producto | 2 |

## Reglas de negocio

| ID | Regla | Fuente |
|---|---|---|
| RN-1 | El código del producto es único y no se modifica | 2 |
| RN-2 | Tasa entre 0 % y 100 %; monto mínimo no negativo | 2 |
| RN-3 | En USD solo puede haber cuentas de ahorros o CDT | 2 |
| RN-4 | Un producto inactivo no se actualiza hasta reactivarlo | 2 |
| RN-5 | Un cliente no puede tener dos solicitudes pendientes del mismo producto | 2 |

## Requisitos no funcionales

| ID | Requisito | Fuente |
|---|---|---|
| RNF-1 | La consulta por código se usa mucho y debe responder rápido | 2 |
| RNF-2 | Si productos no responde, ninguna solicitud se aprueba por error ni se pierde en silencio | 2 |
| RNF-3 | Se instala en un equipo que solo tiene Git y Docker, siguiendo el README | 4 |
| RNF-4 | Errores con mensajes claros y códigos HTTP correctos | 3 |
| RNF-5 | Sin contraseñas ni llaves reales en el repositorio | 4 |

## Requisitos técnicos obligatorios

| ID | Requisito | Fuente |
|---|---|---|
| RT-1 | Java 17 o superior y Spring Boot 3, con Spring MVC, Spring Data JPA y validaciones | 3 |
| RT-2 | Una base por microservicio, con scripts versionados en Flyway o Liquibase | 3 |
| RT-3 | REST con RestClient, WebClient u OpenFeign; eventos con Kafka o RabbitMQ | 3 |
| RT-4 | JUnit 5 y Mockito en ambos, incluida una prueba que simule la respuesta del otro | 3 |
| RT-5 | Maven o Gradle | 3 |
| RT-6 | `docker compose up` levanta los dos servicios, sus bases y el broker | 3 |

## Entregables

| ID | Entregable | Fuente |
|---|---|---|
| EN-1 | Repositorio Git accesible para el banco, con commits frecuentes | 4 |
| EN-2 | README con los ocho puntos solicitados | 4 |
| EN-3 | `.env.example` y `.gitignore` | 4 |
| EN-4 | Diagramas de arquitectura, modelo de datos y secuencia | 5 |

## Requisitos opcionales

| ID | Adicional | Decisión |
|---|---|---|
| OP-1 | Arquitectura hexagonal y patrones | Incluido en el diseño |
| OP-2 | Caché en productos | Si hay tiempo |
| OP-3 | Tiempo máximo de espera, reintentos y circuit breaker | Tiempo máximo incluido; el resto, si hay tiempo |
| OP-4 | Consumidor que tolere eventos repetidos | Incluido en el diseño |
| OP-5 | API Gateway | No se hará |
| OP-6 | Seguridad con JWT y roles | No se hará; queda como mejora |
| OP-7 | Identificador de correlación | Si hay tiempo |
| OP-8 | OpenAPI/Swagger | Si hay tiempo |
| OP-9 | Testcontainers y JaCoCo | Si hay tiempo |
| OP-10 | Integración continua | Si hay tiempo |
| OP-11 | Frontend en Angular | No se hará |

## Estados de una solicitud

| Desde | Acción | Hasta | Condición |
|---|---|---|---|
| (nueva) | Crear | `PENDIENTE` | Cumple todas las validaciones |
| (nueva) | Crear | `RECHAZADA` | Incumple alguna; se guarda el motivo |
| `PENDIENTE` | Aprobar | `APROBADA` | El producto sigue activo |
| `PENDIENTE` | Aprobar | `RECHAZADA` | El producto ya no está activo |
| `PENDIENTE` | Llega el evento | `RECHAZADA` | Motivo "producto desactivado" |
| `APROBADA` o `RECHAZADA` | Cualquiera | Sin cambio | Son estados finales |

## Criterios de aceptación

| ID | Dado | Cuando | Entonces | Cubre |
|---|---|---|---|---|
| CA-01 | Un código nuevo y datos válidos | Se registra el producto | 201 y estado `ACTIVO` | RF-P1 |
| CA-02 | Un código ya registrado | Se registra otra vez | 409 y sigue habiendo uno | RN-1 |
| CA-03 | Una tasa de 0 o de 100 | Se registra | 201 | RN-2 |
| CA-04 | Una tasa de -0,01 o 100,01, o un mínimo negativo | Se registra | 400 indicando el campo | RN-2, RNF-4 |
| CA-05 | Un crédito de consumo en USD | Se registra | 422 | RN-3 |
| CA-06 | Un CDT en COP | Se actualiza a tarjeta de crédito en USD | 422 y no cambia | RN-3, RF-P4 |
| CA-07 | Un producto inactivo | Se actualiza | 409. Tras reactivarlo, 200 | RN-4, RF-P6 |
| CA-08 | Productos activos e inactivos | Se lista sin filtro de estado | Solo aparecen los activos | RF-P5 |
| CA-09 | Productos de varios tipos y tasas | Se lista por tipo y rango de tasa | Solo los que cumplen, paginados | RF-P3 |
| CA-10 | Un producto que cumple todo | Se crea la solicitud | 201 y `PENDIENTE` | RF-S1, RF-C1 |
| CA-11 | Un monto igual al mínimo | Se crea la solicitud | 201 y `PENDIENTE` | RF-C1 |
| CA-12 | Producto inexistente, inactivo, en otra moneda o monto insuficiente | Se crea la solicitud | 201 y `RECHAZADA` con el motivo de ese caso | RF-S1, RF-C1 |
| CA-13 | Productos apagado o sin responder a tiempo | Se crea la solicitud | 503 con mensaje claro y nada guardado | RNF-2 |
| CA-14 | Una pendiente del mismo cliente y producto | Se crea otra | 409 | RN-5 |
| CA-15 | Dos peticiones iguales simultáneas | Se crean | Una 201 y otra 409 | RN-5 |
| CA-16 | Una solicitud pendiente y su producto activo | Se aprueba | 200 y `APROBADA` | RF-S2 |
| CA-17 | Una solicitud aprobada o rechazada | Se aprueba | 409 y no cambia | RF-S2 |
| CA-18 | Productos apagado | Se aprueba una pendiente | 503 y sigue `PENDIENTE` | RNF-2 |
| CA-19 | Solicitudes pendientes y aprobadas de un producto | Se desactiva el producto | Las pendientes quedan `RECHAZADA` con "producto desactivado"; las aprobadas no cambian | RF-C2 |
| CA-20 | El mismo evento entregado dos veces | Se procesa | El resultado es el mismo que con una | RF-C2 |
| CA-21 | RabbitMQ apagado | Se desactiva un producto y luego vuelve RabbitMQ | El evento se publica y las pendientes se rechazan | RF-C2 |
| CA-22 | Un clon limpio y solo Git y Docker | Se siguen los pasos del README | Los dos servicios responden | RNF-3, RT-6 |
| CA-23 | El plan de la consulta por código | Se revisa con `EXPLAIN` | Usa el índice único | RNF-1 |

## Casos límite

- Monto igual al mínimo y tasas exactas de 0 y 100: son válidos.
- Una solicitud incumple varias validaciones a la vez: se informa la primera, en este orden: existe, activo, moneda, monto. Comparar montos de monedas distintas no tendría sentido.
- El producto cambia entre la creación y la aprobación: al aprobar solo se comprueba que siga activo. Las condiciones aceptadas al crear se mantienen.
- El producto se desactiva mientras se crea la solicitud: puede quedar pendiente después de pasar el evento. La aprobación lo detecta.
- El evento llega tarde y el producto ya se reactivó: no rechaza solicitudes posteriores a la desactivación.
- Un asesor aprueba mientras llega el evento: gana el primero que guarda; el otro no lo sobrescribe.
- Un cliente rechazado vuelve a solicitar el mismo producto: se permite, porque no tiene una pendiente.

Los fallos de servicios, bases de datos y broker están en [ARQUITECTURA.md](ARQUITECTURA.md#qué-pasa-si-algo-falla).

## Supuestos y ambigüedades

| Lo que el documento no aclara | Supuesto |
|---|---|
| Pide registrar el "estado", pero no con qué valor empieza | El producto nace activo |
| Menciona reactivar, sin pedir la operación | Se agrega un endpoint |
| Qué ve la app de clientes | El listado muestra solo activos salvo que se filtre por estado. La consulta por código devuelve también inactivos, porque solicitudes necesita distinguirlos |
| Qué responder ante una segunda solicitud pendiente | 409, sin guardar otra |
| Si una solicitud rechazada es un error HTTP | No: se creó y quedó guardada, así que responde 201 |
| Qué pasa si el producto se desactivó al momento de aprobar | Se rechaza y se responde 409 |
| Qué campos se pueden actualizar | Todos menos código y estado; se vuelven a aplicar las reglas |
| Formato del código | De 3 a 20 letras mayúsculas, números o guiones |
| Cuánto es "rápido" | No da una cifra. Se garantiza el uso del índice |
| Quién puede hacer cada acción | Sin autenticación en esta versión: JWT es opcional |

## Matriz de trazabilidad

| Requisito | Diseño | Criterios | Estado |
|---|---|---|---|
| RF-P1, RN-1, RN-2, RN-3 | API de productos, modelo de datos | CA-01 a CA-06 | Pendiente |
| RF-P2, RNF-1 | Índice único en `codigo` | CA-23 | Pendiente |
| RF-P3 | API de productos | CA-08, CA-09 | Pendiente |
| RF-P4, RF-P6, RN-4 | Estados del producto | CA-06, CA-07 | Pendiente |
| RF-P5 | Estados del producto | CA-08, CA-19 | Pendiente |
| RF-S1, RF-C1 | Secuencia de creación, [ADR 0003](adr/0003-rest-sincrono-con-restclient.md) | CA-10 a CA-12 | Pendiente |
| RF-S2 | Estados de la solicitud | CA-16 a CA-18 | Pendiente |
| RF-S3, RF-S4 | API de solicitudes | CA-10, CA-14 | Pendiente |
| RF-C2 | [ADR 0004](adr/0004-rabbitmq-para-eventos.md), [0005](adr/0005-outbox-transaccional.md) y [0006](adr/0006-consumidor-idempotente-y-cola-de-fallidos.md) | CA-19 a CA-21 | Pendiente |
| RN-5 | Índice único parcial | CA-14, CA-15 | Pendiente |
| RNF-2 | [ADR 0003](adr/0003-rest-sincrono-con-restclient.md) | CA-13, CA-18 | Pendiente |
| RNF-3, RT-6 | Docker Compose | CA-22 | Pendiente |
| RNF-4 | Formato de errores en [CONTRATOS.md](CONTRATOS.md#errores) | CA-04, CA-13 | Pendiente |
| RNF-5, EN-3 | `.env.example` | Revisión antes de entregar | Pendiente |
| RT-1 a RT-5 | [ADR 0003](adr/0003-rest-sincrono-con-restclient.md), [0004](adr/0004-rabbitmq-para-eventos.md) y [0007](adr/0007-versiones.md) | Compilación y pruebas | Pendiente |
| EN-1 | Este repositorio | Revisión antes de entregar | En curso |
| EN-2 | README | Revisión antes de entregar | Pendiente |
| EN-4 | [ARQUITECTURA.md](ARQUITECTURA.md) | Revisión antes de entregar | Hecho |

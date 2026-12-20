# Arquitectura

Estado: propuesta de la fase 1. Las decisiones y sus alternativas están en [adr/](adr/). Los contratos REST y del evento están en [CONTRATOS.md](CONTRATOS.md).

## Vista general

Dos microservicios independientes, cada uno con su base de datos. Se comunican por REST cuando necesitan una respuesta inmediata y por un evento cuando uno informa de algo que ya ocurrió.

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

## Responsabilidad de cada microservicio

| | Productos | Solicitudes |
|---|---|---|
| Es dueño de | El catálogo y sus reglas | Las solicitudes y su ciclo de vida |
| Decide | Si un producto es válido, activo o modificable | Si una solicitud queda pendiente, aprobada o rechazada |
| Publica | `producto.desactivado` | Nada |
| No sabe | Que existen las solicitudes | Cómo se guarda o se edita un producto |

Ningún servicio lee la base de datos del otro.

## Interior de cada microservicio

Arquitectura hexagonal. Las flechas indican quién conoce a quién: todas apuntan hacia el dominio.

```mermaid
flowchart LR
    subgraph infraestructura[Infraestructura]
        rest[Controlador REST]
        escucha[Consumidor RabbitMQ]
        jpa[Repositorio JPA]
        http[Cliente REST de productos]
    end
    subgraph aplicacion[Aplicación]
        caso[Casos de uso]
        prep[[Puerto RepositorioSolicitudes]]
        pcat[[Puerto CatalogoProductos]]
    end
    subgraph dominio[Dominio]
        sol[Solicitud y sus reglas]
    end

    rest --> caso
    escucha --> caso
    caso --> sol
    caso --> prep
    caso --> pcat
    jpa -. implementa .-> prep
    http -. implementa .-> pcat
```

El ejemplo es `solicitudes`. En `productos` los puertos de salida son `RepositorioProductos` y `PublicadorEventos`.

## Estados de negocio

Producto:

```mermaid
stateDiagram-v2
    [*] --> ACTIVO: registrar
    [*] --> INACTIVO: registrar como inactivo
    ACTIVO --> ACTIVO: actualizar
    ACTIVO --> INACTIVO: desactivar (publica evento)
```

Solicitud:

```mermaid
stateDiagram-v2
    [*] --> PENDIENTE: crear, pasa las validaciones
    [*] --> RECHAZADA: crear, no las pasa
    PENDIENTE --> APROBADA: aprobar, producto sigue activo
    PENDIENTE --> RECHAZADA: producto desactivado
    APROBADA --> [*]
    RECHAZADA --> [*]
```

`APROBADA` y `RECHAZADA` son finales. Desactivar un producto no afecta a las solicitudes ya aprobadas.

## Modelo de datos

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

`PRODUCTOS` está en la base de productos y `SOLICITUDES` en la de solicitudes. La línea punteada es una relación lógica, no una llave foránea.

Restricciones que aplica la base de datos, además del código:

- `productos.codigo` es único. Su índice hace rápida la consulta por código.
- `CHECK` para el rango de la tasa y el monto mínimo. La regla de productos en USD está solo en el dominio: es una política del banco que puede cambiar, y así se modifica en un único lugar.
- Índice único parcial en solicitudes: `(codigo_producto, documento_cliente) WHERE estado = 'PENDIENTE'`. Impide dos pendientes del mismo producto aunque lleguen dos peticiones a la vez. El producto va primero para que el evento encuentre rápido las pendientes de ese producto.

## Secuencia: crear una solicitud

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

## Secuencia: desactivar un producto

```mermaid
sequenceDiagram
    actor A as Área comercial
    participant P as Productos
    participant DP as BD productos
    participant R as RabbitMQ
    participant S as Solicitudes
    participant DS as BD solicitudes

    A->>P: POST /api/v1/productos/{codigo}/desactivar
    P->>DP: Iniciar transacción y marcar INACTIVO
    P->>R: Publicar producto.desactivado
    alt RabbitMQ confirma
        R-->>P: Recibido
        P->>DP: Confirmar la transacción
        P-->>A: 204 No Content
        R->>S: Entregar evento
        S->>DS: Rechazar las pendientes de ese producto
        S-->>R: ACK
    else RabbitMQ no responde
        P->>DP: Deshacer la transacción
        P-->>A: 503, el producto sigue activo
    end
```

## Qué pasa si algo falla

| Falla | Qué ocurre | Qué ve el usuario |
|---|---|---|
| Productos no responde al crear una solicitud | No se guarda nada | 503 con un mensaje para intentar más tarde |
| Productos no responde al aprobar | La solicitud sigue `PENDIENTE` | 503 |
| Solicitudes está caído | El evento espera en la cola | El catálogo funciona normal |
| RabbitMQ está caído al desactivar | Se deshace el cambio y el producto sigue activo | 503: intente más tarde |
| El evento llega dos veces | La segunda vez no hay pendientes que cambiar | Nada |
| El evento no se puede procesar | Reintentos y, si persiste, cola de fallidos | Las solicitudes siguen pendientes; aprobarlas se impide al revalidar |
| La BD de un servicio está caída | Ese servicio responde error; el otro sigue | 503 en ese servicio |

## Consistencia eventual

Entre la desactivación y el momento en que solicitudes procesa el evento, puede haber solicitudes `PENDIENTE` de un producto inactivo. Se acepta ese intervalo porque la acción que sí importa, aprobar, vuelve a consultar a productos por REST.

Esto cubre también una carrera: productos responde "activo", el producto se desactiva, el evento se procesa y solo después se guarda la solicitud. El evento ya pasó y no la rechazará, pero la aprobación sí.

## Acoplamiento

- **REST:** acoplamiento en el tiempo. Solicitudes necesita que productos esté disponible para crear y aprobar. Es inevitable: la prueba exige validar antes de responder.
- **Evento:** sin acoplamiento en el tiempo. Productos no conoce a sus consumidores.
- **Contrato:** los dos comparten la forma del JSON. Cada servicio tiene sus propias clases y solo lee los campos que usa.

## Escalabilidad

Los servicios no guardan estado en memoria, así que se pueden ejecutar varias instancias. Puntos a vigilar:

- Varias instancias de solicitudes se reparten los mensajes de la misma cola.
- La consulta por código es la más usada. El índice único cubre el requisito; una caché es un adicional.

## Patrones de diseño

Los que se usan, y el problema que resuelve cada uno:

| Patrón | Problema que resuelve aquí |
|---|---|
| Puertos y adaptadores | Probar las reglas sin base de datos, sin RabbitMQ y sin el otro servicio |
| Repositorio | El dominio pide y guarda objetos sin conocer SQL ni JPA |
| DTO | Cambiar el modelo interno sin romper la API |
| Consumidor idempotente | RabbitMQ puede entregar el mismo evento más de una vez |
| Bloqueo optimista | Un asesor aprueba mientras el evento rechaza la misma solicitud |

Los que se descartaron:

| Patrón | Por qué no hace falta |
|---|---|
| Outbox | Cierra el caso poco probable descrito en el [ADR 0005](adr/0005-publicar-antes-de-confirmar.md). Queda como mejora |
| Saga | No hay una operación repartida entre servicios que haya que deshacer |
| CQRS | Lecturas y escrituras son pocas y usan el mismo modelo |
| Event Sourcing | Nadie necesita reconstruir el historial de cambios |
| Estrategia o fábrica por tipo de producto | Solo una regla depende del tipo, la de los productos en USD: basta una condición |
| Librería compartida de modelos | Obligaría a publicar los dos servicios a la vez |

## Estructura del repositorio

```
prueba-tecnica/
├── README.md
├── compose.yaml
├── .env.example
├── .gitignore
├── docs/
├── productos/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/banco/productos/
│       │   ├── dominio/          Producto, TipoProducto, Moneda, EstadoProducto
│       │   │   └── excepciones/  errores del negocio
│       │   ├── aplicacion/       casos de uso
│       │   │   └── puertos/      RepositorioProductos, PublicadorEventos
│       │   └── infraestructura/
│       │       ├── rest/         controladores, DTO, manejo de errores
│       │       ├── persistencia/ entidades JPA y repositorios
│       │       ├── mensajeria/   publicación en RabbitMQ
│       │       └── configuracion/
│       └── resources/db/migration/   scripts de Flyway
└── solicitudes/                  misma estructura
    └── …/infraestructura/
        ├── rest/
        ├── clienteproductos/     adaptador RestClient
        ├── persistencia/
        ├── mensajeria/           consumidor
        └── configuracion/
```

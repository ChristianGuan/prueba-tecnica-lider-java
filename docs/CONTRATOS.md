# Contratos

## API de productos (puerto 8081)

| Método y ruta | Uso | Éxito | Errores |
|---|---|---|---|
| `POST /api/v1/productos` | Registrar | 201 | 400, 409 código repetido, 422 |
| `GET /api/v1/productos/{codigo}` | Consultar, activo o inactivo | 200 | 404 |
| `GET /api/v1/productos` | Listar. Filtros: `tipo`, `estado`, `tasaMin`, `tasaMax`, `page`, `size` | 200 | 400 |
| `PUT /api/v1/productos/{codigo}` | Actualizar | 200 | 400, 404, 409 inactivo, 422 |
| `POST /api/v1/productos/{codigo}/desactivar` | Desactivar | 204 | 404, 503 RabbitMQ no responde |

- Sin el filtro `estado`, el listado devuelve solo productos activos.
- Desactivar un producto ya inactivo responde 204 y no publica otro evento.
- El cuerpo del `PUT` no incluye `codigo` ni `estado`.

Cuerpo para registrar:

```json
{
  "codigo": "CDT-001",
  "nombre": "CDT 180 días",
  "tipo": "CDT",
  "descripcion": "Certificado de depósito a término",
  "tasaInteresAnual": 9.5,
  "montoMinimoApertura": 1000000,
  "moneda": "COP",
  "estado": "ACTIVO"
}
```

La respuesta agrega `creadoEn` y `actualizadoEn`. El encabezado `Location` trae la dirección del producto creado.

Respuesta del listado, por ejemplo con `?tipo=CDT&page=1&size=2`:

```json
{
  "elementos": [
    { "codigo": "CDT-003", "...": "los mismos campos de un producto" },
    { "codigo": "CDT-004", "...": "los mismos campos de un producto" }
  ],
  "numero": 1,
  "tamano": 2,
  "total": 5
}
```

`page` empieza en 0. `size` es 20 si no se envía y 100 como máximo. Los productos salen ordenados por código.

`tipo`: `CUENTA_AHORROS`, `CUENTA_CORRIENTE`, `CDT`, `TARJETA_CREDITO`, `CREDITO_CONSUMO`. `moneda`: `COP`, `USD`. `estado`: `ACTIVO`, `INACTIVO`.

## API de solicitudes (puerto 8082)

| Método y ruta | Uso | Éxito | Errores |
|---|---|---|---|
| `POST /api/v1/solicitudes` | Crear | 201, `PENDIENTE` o `RECHAZADA` | 400, 409 ya tiene una pendiente, 503 |
| `POST /api/v1/solicitudes/{id}/aprobar` | Aprobar | 200 | 404, 409, 503 |
| `GET /api/v1/solicitudes/{id}` | Consultar | 200 | 404 |
| `GET /api/v1/solicitudes?documentoCliente=` | Listar las de un cliente | 200 | 400 |

Al aprobar, 409 significa que la solicitud no está pendiente o que el producto ya no está activo. En el segundo caso la solicitud queda `RECHAZADA`.

El listado devuelve un arreglo con las solicitudes del cliente, de la más reciente a la más antigua. Si no tiene, devuelve un arreglo vacío.

Cuerpo para crear:

```json
{
  "documentoCliente": "1020304050",
  "codigoProducto": "CDT-001",
  "montoInicial": 1500000,
  "moneda": "COP"
}
```

Respuesta de una solicitud rechazada:

```json
{
  "id": "5f0c7c1e-6a52-4c2f-9a43-2f1f5f6f8a10",
  "documentoCliente": "1020304050",
  "codigoProducto": "CDT-001",
  "montoInicial": 500000,
  "moneda": "COP",
  "estado": "RECHAZADA",
  "motivoRechazo": "El monto inicial no cubre el monto mínimo de apertura",
  "creadaEn": "2026-12-19T15:04:05Z",
  "actualizadaEn": "2026-12-19T15:04:05Z"
}
```

## Qué usa solicitudes de la API de productos

Solo `GET /api/v1/productos/{codigo}` y, de la respuesta, `estado`, `moneda` y `montoMinimoApertura`. Ignora los demás campos, para que productos pueda agregar otros sin romperla.

| Respuesta de productos | Interpretación |
|---|---|
| 200 | Se aplican las reglas |
| 404 | El producto no existe: solicitud rechazada |
| Cualquier otra respuesta, datos incompletos, tiempo agotado o conexión rechazada | No se sabe: 503 al cliente |

## Errores

Todas las respuestas de error usan el formato estándar `application/problem+json` (RFC 9457):

```json
{
  "type": "about:blank",
  "title": "Servicio no disponible",
  "status": 503,
  "detail": "No pudimos validar el producto en este momento. Intente de nuevo en unos minutos.",
  "instance": "/api/v1/solicitudes"
}
```

Los 400 agregan `errores`, con el motivo de cada campo:

```json
{
  "type": "about:blank",
  "title": "Datos inválidos",
  "status": 400,
  "detail": "Revise estos campos: tasaInteresAnual",
  "instance": "/api/v1/productos",
  "errores": { "tasaInteresAnual": "debe ser menor que o igual a 100" }
}
```

| Código | Cuándo |
|---|---|
| 400 | Falta un campo, o su formato o su rango es inválido |
| 404 | El recurso no existe |
| 409 | El estado actual no permite la operación, o alguien cambió el mismo recurso a la vez |
| 422 | Los datos son válidos, pero incumplen una regla de negocio, como un crédito en USD |
| 500 | Un error inesperado. El detalle queda en el log, no en la respuesta |
| 503 | La base de datos, RabbitMQ o el otro servicio no responden |

## Evento `producto.desactivado`

| Elemento | Valor |
|---|---|
| Exchange | `productos.eventos`, tipo topic, durable |
| Routing key | `producto.desactivado` |
| Cola | `solicitudes.producto-desactivado`, durable |
| Cola de fallidos | `solicitudes.producto-desactivado.dlq` |

```json
{
  "eventoId": "0d9f5b1e-3c1a-4a55-8f0e-0b7c2f4f9c11",
  "codigoProducto": "CDT-001",
  "ocurridoEn": "2026-12-19T15:04:05Z"
}
```

- `eventoId`: identifica el evento para rastrearlo en los logs y reconocer repetidos.
- `ocurridoEn`: momento de la desactivación, para los logs.

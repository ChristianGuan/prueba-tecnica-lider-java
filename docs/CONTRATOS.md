# Contratos

## API de productos (puerto 8081)

| Método y ruta | Uso | Éxito | Errores |
|---|---|---|---|
| `POST /api/v1/productos` | Registrar | 201 | 400, 409 código repetido, 422 |
| `GET /api/v1/productos/{codigo}` | Consultar, activo o inactivo | 200 | 404 |
| `GET /api/v1/productos` | Listar. Filtros: `tipo`, `estado`, `tasaMin`, `tasaMax`, `page`, `size` | 200 | 400 |
| `PUT /api/v1/productos/{codigo}` | Actualizar | 200 | 400, 404, 409 inactivo, 422 |
| `POST /api/v1/productos/{codigo}/desactivar` | Desactivar | 204 | 404 |
| `POST /api/v1/productos/{codigo}/reactivar` | Reactivar | 204 | 404 |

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
  "moneda": "COP"
}
```

La respuesta agrega `estado`, `creadoEn` y `actualizadoEn`.

`tipo`: `CUENTA_AHORROS`, `CUENTA_CORRIENTE`, `CDT`, `TARJETA_CREDITO`, `CREDITO_CONSUMO`. `moneda`: `COP`, `USD`.

`codigo`: de 3 a 20 letras mayúsculas, números o guiones.

## API de solicitudes (puerto 8082)

| Método y ruta | Uso | Éxito | Errores |
|---|---|---|---|
| `POST /api/v1/solicitudes` | Crear | 201, `PENDIENTE` o `RECHAZADA` | 400, 409 ya tiene una pendiente, 503 |
| `POST /api/v1/solicitudes/{id}/aprobar` | Aprobar | 200 | 404, 409, 503 |
| `GET /api/v1/solicitudes/{id}` | Consultar | 200 | 404 |
| `GET /api/v1/solicitudes?documentoCliente=` | Listar las de un cliente | 200 | 400 |

Al aprobar, 409 significa que la solicitud no está pendiente o que el producto ya no está activo. En el segundo caso la solicitud queda `RECHAZADA`.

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
  "creadaEn": "2026-12-19T15:04:05Z"
}
```

## Qué usa solicitudes de la API de productos

Solo `GET /api/v1/productos/{codigo}` y, de la respuesta, `estado`, `moneda` y `montoMinimoApertura`. Ignora los demás campos, para que productos pueda agregar otros sin romperla.

| Respuesta de productos | Interpretación |
|---|---|
| 200 | Se aplican las reglas |
| 404 | El producto no existe: solicitud rechazada |
| 5xx, tiempo agotado o conexión rechazada | No se sabe: 503 al cliente |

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

| Código | Cuándo |
|---|---|
| 400 | Falta un campo o su formato es inválido |
| 404 | El recurso no existe |
| 409 | El estado actual no permite la operación |
| 422 | Los datos son válidos, pero incumplen una regla de negocio, como un crédito en USD |
| 503 | Un servicio del que dependemos no responde |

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
  "version": 1,
  "codigoProducto": "CDT-001",
  "ocurridoEn": "2026-12-19T15:04:05Z"
}
```

- `eventoId`: identifica el evento para rastrearlo en los logs y reconocer repetidos.
- `version`: versión del contrato. Agregar campos no la cambia; quitar o renombrar, sí.
- `ocurridoEn`: momento de la desactivación. Solo se rechazan solicitudes creadas hasta ese instante.

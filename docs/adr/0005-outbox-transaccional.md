# 0005. Guardar el evento en la base antes de publicarlo (outbox)

Estado: propuesta · 2026-12-19

## Contexto

Desactivar implica dos escrituras en sistemas distintos: PostgreSQL y RabbitMQ. No comparten transacción. Si el producto se guarda y RabbitMQ está caído, el evento se pierde y las solicitudes quedan pendientes.

## Decisión

Guardar el evento en la tabla `eventos_salida`, en la misma transacción que desactiva el producto. Una tarea programada lo publica y lo marca como publicado solo cuando RabbitMQ lo confirma.

## Alternativas

- **Publicar después de guardar:** más simple. Pierde el evento si el proceso o el broker fallan en ese instante.
- **Publicar antes de guardar:** puede anunciar una desactivación que luego no se guardó.
- **Debezium:** lee los cambios directamente de PostgreSQL. Exige operar más infraestructura.

## Consecuencias

- El evento no se pierde aunque RabbitMQ esté caído.
- Garantiza al menos una entrega, no exactamente una: si el proceso cae entre publicar y marcar, se publica otra vez. El consumidor debe tolerar repetidos.
- El evento sale con un retraso de hasta unos segundos.
- Hay que limpiar periódicamente la tabla en un entorno real.

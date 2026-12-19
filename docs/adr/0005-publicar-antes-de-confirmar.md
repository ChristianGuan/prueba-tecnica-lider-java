# 0005. Publicar el evento antes de confirmar la desactivación

Estado: propuesta · 2026-12-19

## Contexto

Desactivar implica dos escrituras en sistemas distintos, PostgreSQL y RabbitMQ, que no comparten transacción. Si el producto queda inactivo y el evento no sale, sus solicitudes siguen pendientes sin que nadie lo note.

## Decisión

Dentro de la transacción se marca el producto como inactivo y se publica el evento, esperando la confirmación de RabbitMQ. Solo entonces se confirma la transacción. Si RabbitMQ no responde, se deshace el cambio y se devuelve 503.

## Alternativas

- **Publicar después de confirmar:** si RabbitMQ está caído, el producto queda inactivo y el evento se pierde.
- **Outbox transaccional:** guarda el evento en una tabla junto con el cambio y una tarea lo publica después. Es la solución más sólida y la primera mejora que haría. Se dejó fuera porque agrega una tabla y un proceso que la prueba no pide.

## Consecuencias

- Con RabbitMQ caído no se puede desactivar, pero el sistema queda coherente y el usuario lo sabe.
- Queda un caso poco probable: RabbitMQ recibe el evento y después falla la confirmación en PostgreSQL. Se rechazarían solicitudes de un producto que sigue activo. El outbox lo resolvería.

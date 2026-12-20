# 0005. Publicar el evento antes de confirmar la desactivación

Estado: aceptada · 2026-12-20

## Contexto

Desactivar implica dos escrituras en sistemas distintos, PostgreSQL y RabbitMQ, que no comparten transacción. Si el producto queda inactivo y el evento no sale, sus solicitudes siguen pendientes sin que nadie lo note.

## Decisión

Dentro de la transacción se marca el producto como inactivo y se publica el evento, esperando la confirmación de RabbitMQ durante 2 segundos como máximo. Solo entonces se confirma la transacción. Si RabbitMQ no responde, se deshace el cambio y se devuelve 503.

## Alternativas

- **Publicar después de confirmar:** si RabbitMQ está caído, el producto queda inactivo y el evento se pierde.
- **Outbox transaccional:** guarda el evento en una tabla junto con el cambio y una tarea lo publica después. Es la solución más sólida y la primera mejora que haría. Se dejó fuera porque agrega una tabla y un proceso que la prueba no pide.

## Consecuencias

- Con RabbitMQ caído no se puede desactivar, pero el sistema queda coherente y el usuario lo sabe.
- La conexión a la base de datos queda ocupada mientras RabbitMQ confirma. Se acepta porque desactivar un producto es poco frecuente y la espera tiene un límite.
- Queda un caso poco probable: RabbitMQ recibe el evento, pero su confirmación llega tarde o falla después la de PostgreSQL. Se rechazarían solicitudes de un producto que sigue activo. El outbox lo resolvería.

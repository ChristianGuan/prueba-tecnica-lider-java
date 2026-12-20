# 0004. RabbitMQ para el evento de desactivación

Estado: aceptada · 2026-12-20

## Contexto

Al desactivar un producto hay que rechazar sus solicitudes pendientes. La prueba permite Kafka o RabbitMQ.

## Decisión

RabbitMQ, con un exchange de tipo topic y una cola durable que pertenece a solicitudes.

## Alternativas

- **Kafka:** conserva el historial y permite releerlo, y soporta volúmenes muy altos. Aquí hay un solo evento, de bajo volumen, que no hace falta releer.
- **Exchange direct:** suficiente para un evento. Con topic, un consumidor futuro, como auditoría, podría suscribirse a `producto.*` sin cambiar el productor.

## Consecuencias

- Reintentos y cola de fallidos con poca configuración.
- La cola la crea solicitudes al arrancar. Antes de su primer arranque el evento no tendría dónde quedar, pero tampoco habría solicitudes que rechazar.
- Los mensajes procesados se borran. Si más adelante se necesitara el historial, habría que guardarlo o reconsiderar Kafka.

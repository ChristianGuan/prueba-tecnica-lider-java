# 0002. Arquitectura hexagonal, aplicada con moderación

Estado: propuesta · 2026-12-19

## Contexto

Solicitudes depende de una base de datos, de otro servicio por REST y de RabbitMQ. Sus reglas deben poder probarse sin levantar nada de eso.

## Decisión

Separar dominio, aplicación e infraestructura. El dominio no importa Spring, JPA ni RabbitMQ. La aplicación define interfaces para lo que necesita de afuera y la infraestructura las implementa.

Para no agregar código sin beneficio, los casos de uso son clases sin interfaz: solo hay interfaces en los puertos de salida.

## Alternativas

- **Capas (controlador, servicio, repositorio):** menos archivos y suficiente para un CRUD. Productos está cerca de serlo; se usa la misma estructura para que el equipo trabaje igual en los dos servicios.
- **Hexagonal estricta, con interfaz por cada caso de uso:** duplica archivos con una sola implementación cada uno.

## Consecuencias

- Las reglas se prueban con JUnit puro, en milisegundos.
- Cambiar RabbitMQ por Kafka afecta a un adaptador, no a las reglas.
- Hay que convertir entre entidad JPA y objeto de dominio.

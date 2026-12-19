# Catálogo de productos financieros

Dos microservicios en Java y Spring Boot: uno administra el catálogo de productos y el otro recibe las solicitudes de apertura. Se comunican por REST y por eventos con RabbitMQ.

En construcción. Por ahora está disponible el diseño:

- [Requisitos, criterios de aceptación y supuestos](docs/REQUISITOS.md)
- [Arquitectura y diagramas](docs/ARQUITECTURA.md)
- [Contratos de las API y del evento](docs/CONTRATOS.md)
- [Registro de decisiones](docs/adr/README.md)
- [Colección de Postman](docs/postman/catalogo.postman_collection.json), por ahora con la API de productos

## Supuestos

El detalle está en [REQUISITOS.md](docs/REQUISITOS.md#interpretaciones).

- Una segunda solicitud pendiente del mismo cliente y producto responde 409 y no se guarda.
- Una solicitud que no pasa las validaciones se guarda como rechazada y responde 201.
- El listado de productos muestra solo los activos, salvo que se filtre por estado.
- Al aprobar se vuelve a consultar el producto, para no aprobar por error.

## Mejoras con más tiempo

- **Outbox transaccional:** garantizar que el evento salga aunque RabbitMQ esté caído, sin impedir la desactivación.
- **Reactivar productos:** una regla menciona la reactivación, pero no se pide la operación.
- **Seguridad con JWT y roles:** administrador para productos y asesor para aprobar.
- **Versión en el contrato del evento:** para cambiarlo sin romper a los consumidores.
- **Formato estricto del código de producto:** por ejemplo, solo mayúsculas, números y guiones.

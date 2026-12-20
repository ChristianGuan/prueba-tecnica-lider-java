# 0003. Validar el producto por REST con RestClient

Estado: propuesta · 2026-12-19

## Contexto

Para crear una solicitud hay que saber en ese momento si el producto existe, está activo, usa la misma moneda y cuál es su monto mínimo.

## Decisión

Solicitudes llama a productos con `RestClient`, al crear y otra vez al aprobar. Tiempo máximo: 1 segundo para conectar y 2 para leer. Si productos no responde, se devuelve 503 y no se guarda ni se aprueba nada.

## Alternativas

- **WebClient:** pensado para aplicaciones reactivas. Agrega WebFlux a un servicio que usa Spring MVC y hace una llamada por petición.
- **OpenFeign:** cómodo con muchos clientes. Agrega Spring Cloud para un solo endpoint.
- **Copia local del catálogo alimentada por eventos:** elimina la dependencia en el tiempo. Requiere más eventos y acepta datos desactualizados. Además, la prueba exige REST.

## Consecuencias

- `RestClient` ya viene con Spring MVC: no hay dependencias nuevas.
- Si productos está caído, no se pueden crear ni aprobar solicitudes.
- Solicitudes no abre una transacción mientras espera la respuesta: si productos está lento, no se agotan las conexiones a la base de datos.
- Revalidar al aprobar cierra la ventana de la consistencia eventual, a cambio de una llamada más.

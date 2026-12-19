# 0006. Consumidor idempotente, reintentos limitados y cola de fallidos

Estado: propuesta · 2026-12-19

## Contexto

Un mismo evento puede llegar más de una vez. También puede fallar su procesamiento, por un problema temporal o porque el mensaje es inválido.

## Decisión

El consumidor ejecuta una sola actualización:

```sql
UPDATE solicitudes
SET estado = 'RECHAZADA', motivo_rechazo = 'producto desactivado',
    actualizada_en = now(), version = version + 1
WHERE codigo_producto = :codigo AND estado = 'PENDIENTE' AND creada_en <= :ocurridoEn
```

Si falla, se reintenta un número limitado de veces. Después, el mensaje pasa a la cola de fallidos.

## Por qué cada condición

- `estado = 'PENDIENTE'`: si el evento se repite, no encuentra filas. No toca las aprobadas.
- `creada_en <= :ocurridoEn`: si el evento llega tarde y el producto ya se reactivó, no rechaza las solicitudes nuevas.
- `version + 1`: si un asesor está aprobando a la vez, su cambio falla en lugar de sobrescribir el rechazo.

## Alternativas

- **Tabla de eventos procesados:** necesaria si repetir la operación tuviera efecto, como sumar un saldo. Aquí no lo tiene.
- **Reintentar sin límite:** un mensaje inválido se procesaría sin parar.

## Consecuencias

- La cola de fallidos debe vigilarse: un mensaje allí son solicitudes sin rechazar.
- Se comparan horas de dos servicios. Un desfase entre sus relojes puede dejar alguna solicitud pendiente; la revalidación al aprobar lo cubre.

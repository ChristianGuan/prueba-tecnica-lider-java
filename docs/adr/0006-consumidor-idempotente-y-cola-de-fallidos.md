# 0006. Consumidor idempotente, reintentos limitados y cola de fallidos

Estado: aceptada · 2026-12-20

## Contexto

Un mismo evento puede llegar más de una vez. También puede fallar su procesamiento, por un problema temporal o porque el mensaje es inválido.

## Decisión

El consumidor ejecuta una sola actualización:

```sql
UPDATE solicitudes
SET estado = 'RECHAZADA', motivo_rechazo = 'Producto desactivado',
    actualizada_en = :ahora, version = version + 1
WHERE codigo_producto = :codigoProducto AND estado = 'PENDIENTE'
```

Si falla, se intenta hasta 5 veces en unos 15 segundos, lo que tarda en reiniciarse una base de datos. Después, el mensaje pasa a la cola de fallidos.

## Por qué cada condición

- `estado = 'PENDIENTE'`: si el evento se repite, no encuentra filas. No toca las aprobadas.
- `version + 1`: si un asesor está aprobando a la vez, su cambio falla en lugar de sobrescribir el rechazo.

## Alternativas

- **Tabla de eventos procesados:** necesaria si repetir la operación tuviera efecto, como sumar un saldo. Aquí no lo tiene.
- **Reintentar sin límite:** un mensaje inválido se procesaría sin parar.

## Consecuencias

- La cola de fallidos debe vigilarse: un mensaje allí son solicitudes sin rechazar.

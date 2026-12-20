package com.banco.solicitudes.infraestructura.mensajeria;

import java.util.UUID;

/** Los campos que se leen del mensaje de productos. El contrato está en docs/CONTRATOS.md. */
record ProductoDesactivadoEvento(UUID eventoId, String codigoProducto) {

    /** Sin código no se sabe qué rechazar: el mensaje termina en la cola de fallidos. */
    ProductoDesactivadoEvento {
        if (codigoProducto == null || codigoProducto.isBlank()) {
            throw new IllegalArgumentException("El evento no trae el código del producto");
        }
    }
}

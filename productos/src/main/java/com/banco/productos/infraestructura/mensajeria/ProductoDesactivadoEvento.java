package com.banco.productos.infraestructura.mensajeria;

import java.time.Instant;
import java.util.UUID;

/** El mensaje que viaja como JSON. El contrato está en docs/CONTRATOS.md. */
record ProductoDesactivadoEvento(UUID eventoId, String codigoProducto, Instant ocurridoEn) {
}

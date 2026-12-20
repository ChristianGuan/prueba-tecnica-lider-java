package com.banco.productos.aplicacion.puertos;

import java.time.Instant;

/** Lo que los casos de uso avisan a otros servicios, sin decir cómo se envía. */
public interface PublicadorEventos {

    /**
     * Vuelve solo cuando el aviso quedó entregado.
     *
     * @throws com.banco.productos.dominio.excepciones.EventoNoPublicadoException si no se pudo entregar
     */
    void productoDesactivado(String codigoProducto, Instant ocurridoEn);
}

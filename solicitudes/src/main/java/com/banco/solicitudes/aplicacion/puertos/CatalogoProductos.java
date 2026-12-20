package com.banco.solicitudes.aplicacion.puertos;

import java.util.Optional;

import com.banco.solicitudes.dominio.ProductoConsultado;

/** Lo que los casos de uso necesitan saber del catálogo, sin decir cómo se consulta. */
public interface CatalogoProductos {

    /**
     * Devuelve vacío solo si productos responde que el código no existe.
     *
     * @throws com.banco.solicitudes.dominio.excepciones.ProductosNoDisponibleException si no se pudo saber
     */
    Optional<ProductoConsultado> consultar(String codigoProducto);
}

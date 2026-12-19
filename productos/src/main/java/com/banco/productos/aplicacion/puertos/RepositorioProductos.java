package com.banco.productos.aplicacion.puertos;

import java.util.Optional;

import com.banco.productos.dominio.Producto;

/** Lo que los casos de uso necesitan para guardar y buscar productos, sin decir cómo. */
public interface RepositorioProductos {

    /** @throws com.banco.productos.dominio.excepciones.CodigoRepetidoException si el código ya existe */
    Producto registrar(Producto producto);

    Producto actualizar(Producto producto);

    Optional<Producto> buscarPorCodigo(String codigo);

    Pagina<Producto> listar(FiltroProductos filtro, int numero, int tamano);
}

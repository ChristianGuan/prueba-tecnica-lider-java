package com.banco.productos.aplicacion.puertos;

import java.util.List;

/** Una parte de una lista larga. La primera página es la 0. */
public record Pagina<T>(List<T> elementos, int numero, int tamano, long total) {
}

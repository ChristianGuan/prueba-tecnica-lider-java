package com.banco.productos.aplicacion.puertos;

import java.util.List;
import java.util.function.Function;

/** Una parte de una lista larga. La primera página es la 0. */
public record Pagina<T>(List<T> elementos, int numero, int tamano, long total) {

    /** La misma página con cada elemento convertido en otra cosa. */
    public <R> Pagina<R> convertir(Function<T, R> conversion) {
        return new Pagina<>(elementos.stream().map(conversion).toList(), numero, tamano, total);
    }
}

package com.banco.productos.dominio.excepciones;

/** No se pudo avisar a los demás servicios, así que el cambio no se hizo. */
public class EventoNoPublicadoException extends RuntimeException {

    public EventoNoPublicadoException(Throwable causa) {
        super("No pudimos desactivar el producto en este momento. Intente de nuevo en unos minutos.", causa);
    }
}

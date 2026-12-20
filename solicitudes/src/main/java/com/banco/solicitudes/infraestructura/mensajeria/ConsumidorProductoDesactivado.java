package com.banco.solicitudes.infraestructura.mensajeria;

import com.banco.solicitudes.aplicacion.ServicioSolicitudes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Escucha la cola. Si el método termina bien, RabbitMQ borra el mensaje. Si lanza un error, se reintenta
 * las veces que dice application.yml y después el mensaje pasa a la cola de fallidos.
 */
@Component
class ConsumidorProductoDesactivado {

    private static final Logger log = LoggerFactory.getLogger(ConsumidorProductoDesactivado.class);

    private final ServicioSolicitudes servicio;

    ConsumidorProductoDesactivado(ServicioSolicitudes servicio) {
        this.servicio = servicio;
    }

    @RabbitListener(queues = ConfiguracionRabbit.COLA)
    void recibir(ProductoDesactivadoEvento evento) {
        int rechazadas = servicio.rechazarPendientes(evento.codigoProducto());
        log.info("Evento {} recibido: producto {} desactivado, {} solicitudes rechazadas",
                evento.eventoId(), evento.codigoProducto(), rechazadas);
    }
}

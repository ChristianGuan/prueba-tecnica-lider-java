package com.banco.productos.infraestructura.mensajeria;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

import com.banco.productos.aplicacion.puertos.PublicadorEventos;
import com.banco.productos.dominio.excepciones.EventoNoPublicadoException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.connection.CorrelationData.Confirm;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/** Adaptador: cumple el puerto {@link PublicadorEventos} enviando un mensaje a RabbitMQ. */
@Component
class PublicadorEventosRabbit implements PublicadorEventos {

    private static final Logger log = LoggerFactory.getLogger(PublicadorEventosRabbit.class);
    private static final int ESPERA_MAXIMA_SEGUNDOS = 2;

    private final RabbitTemplate rabbit;

    PublicadorEventosRabbit(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    /** Envía y espera a que RabbitMQ confirme que lo recibió. */
    @Override
    public void productoDesactivado(String codigoProducto, Instant ocurridoEn) {
        var evento = new ProductoDesactivadoEvento(UUID.randomUUID(), codigoProducto, ocurridoEn);
        var confirmacion = new CorrelationData(evento.eventoId().toString());
        try {
            rabbit.convertAndSend(ConfiguracionRabbit.EXCHANGE, ConfiguracionRabbit.PRODUCTO_DESACTIVADO,
                    evento, confirmacion);
            Confirm respuesta = confirmacion.getFuture().orTimeout(ESPERA_MAXIMA_SEGUNDOS, TimeUnit.SECONDS).join();
            if (!respuesta.isAck()) {
                throw new AmqpException("RabbitMQ no aceptó el mensaje: " + respuesta.getReason());
            }
        } catch (AmqpException | CompletionException e) {
            throw new EventoNoPublicadoException(e);
        }
        log.info("Evento {} publicado: producto {} desactivado", evento.eventoId(), codigoProducto);
    }
}

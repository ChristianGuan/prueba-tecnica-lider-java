package com.banco.solicitudes.infraestructura.mensajeria;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Crea la cola de este servicio, la de fallidos y la conexión con el exchange de productos. */
@Configuration
class ConfiguracionRabbit {

    static final String COLA = "solicitudes.producto-desactivado";
    static final String FALLIDOS = COLA + ".dlq";

    private static final String EXCHANGE = "productos.eventos";
    private static final String PRODUCTO_DESACTIVADO = "producto.desactivado";

    /** El mismo que crea productos. Se repite para que no importe cuál de los dos arranca primero. */
    @Bean
    TopicExchange productosEventos() {
        return new TopicExchange(EXCHANGE);
    }

    /** Durable: conserva los mensajes aunque este servicio esté apagado. */
    @Bean
    Queue productoDesactivado() {
        return QueueBuilder.durable(COLA)
                .deadLetterExchange("").deadLetterRoutingKey(FALLIDOS)
                .build();
    }

    @Bean
    Queue fallidos() {
        return QueueBuilder.durable(FALLIDOS).build();
    }

    @Bean
    Binding escucharDesactivaciones(Queue productoDesactivado, TopicExchange productosEventos) {
        return BindingBuilder.bind(productoDesactivado).to(productosEventos).with(PRODUCTO_DESACTIVADO);
    }

    /** Los mensajes viajan como JSON. */
    @Bean
    MessageConverter conversorJson(ObjectMapper json) {
        return new Jackson2JsonMessageConverter(json);
    }
}

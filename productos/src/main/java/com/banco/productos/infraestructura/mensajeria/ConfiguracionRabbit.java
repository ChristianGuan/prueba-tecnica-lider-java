package com.banco.productos.infraestructura.mensajeria;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Productos solo crea el exchange. La cola la crea quien quiera escuchar. */
@Configuration
class ConfiguracionRabbit {

    static final String EXCHANGE = "productos.eventos";
    static final String PRODUCTO_DESACTIVADO = "producto.desactivado";

    @Bean
    TopicExchange productosEventos() {
        return new TopicExchange(EXCHANGE);
    }

    /** Los mensajes viajan como JSON. */
    @Bean
    MessageConverter conversorJson(ObjectMapper json) {
        return new Jackson2JsonMessageConverter(json);
    }
}

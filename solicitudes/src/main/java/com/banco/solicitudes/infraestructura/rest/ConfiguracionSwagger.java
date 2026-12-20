package com.banco.solicitudes.infraestructura.rest;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.context.annotation.Configuration;

/** Portada de Swagger. Los endpoints no se escriben aquí: salen de los controladores. */
@Configuration
@OpenAPIDefinition(info = @Info(title = "Solicitudes", version = "1.0",
        description = "Solicitudes de apertura de los clientes."))
class ConfiguracionSwagger {
}

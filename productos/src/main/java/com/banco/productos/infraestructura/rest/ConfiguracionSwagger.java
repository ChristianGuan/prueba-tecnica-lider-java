package com.banco.productos.infraestructura.rest;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.context.annotation.Configuration;

/** Portada de Swagger. Los endpoints no se escriben aquí: salen de los controladores. */
@Configuration
@OpenAPIDefinition(info = @Info(title = "Productos", version = "1.0",
        description = "Catálogo de productos financieros del banco."))
class ConfiguracionSwagger {
}

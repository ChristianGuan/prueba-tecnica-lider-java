package com.banco.solicitudes.infraestructura.clienteproductos;

import java.util.Optional;

import com.banco.solicitudes.aplicacion.puertos.CatalogoProductos;
import com.banco.solicitudes.dominio.ProductoConsultado;
import com.banco.solicitudes.dominio.excepciones.ProductosNoDisponibleException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Adaptador: cumple el puerto {@link CatalogoProductos} llamando al otro microservicio.
 * Los tiempos máximos de espera están en application.yml.
 */
@Component
class CatalogoProductosRest implements CatalogoProductos {

    private final RestClient productos;

    CatalogoProductosRest(RestClient.Builder builder, @Value("${productos.url}") String url) {
        this.productos = builder.baseUrl(url).build();
    }

    @Override
    public Optional<ProductoConsultado> consultar(String codigoProducto) {
        try {
            ProductoRespuesta respuesta = productos.get()
                    .uri("/api/v1/productos/{codigo}", codigoProducto)
                    .retrieve()
                    .body(ProductoRespuesta.class);
            if (respuesta == null || respuesta.incompleta()) {
                throw new RestClientException("Productos respondió sin los datos necesarios");
            }
            return Optional.of(respuesta.aDominio());
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            throw new ProductosNoDisponibleException(e);
        }
    }
}

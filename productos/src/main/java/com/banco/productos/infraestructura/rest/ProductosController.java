package com.banco.productos.infraestructura.rest;

import java.math.BigDecimal;
import java.net.URI;

import com.banco.productos.aplicacion.ServicioProductos;
import com.banco.productos.aplicacion.puertos.FiltroProductos;
import com.banco.productos.aplicacion.puertos.Pagina;
import com.banco.productos.dominio.EstadoProducto;
import com.banco.productos.dominio.Producto;
import com.banco.productos.dominio.TipoProducto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Traduce HTTP a casos de uso y al revés. No contiene reglas. */
@Tag(name = "Productos")
@RestController
@RequestMapping("/api/v1/productos")
class ProductosController {

    private final ServicioProductos servicio;

    ProductosController(ServicioProductos servicio) {
        this.servicio = servicio;
    }

    @Operation(summary = "Registrar un producto",
            description = "Errores: 400 dato no válido, 409 código repetido, 422 regla del banco incumplida.")
    @ApiResponse(responseCode = "201")
    @PostMapping
    ResponseEntity<ProductoRespuesta> registrar(@Valid @RequestBody RegistrarProductoPeticion peticion) {
        Producto producto = servicio.registrar(peticion.codigo(), peticion.datos(), peticion.estado());
        URI ubicacion = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{codigo}").buildAndExpand(producto.codigo()).encode().toUri();
        return ResponseEntity.created(ubicacion).body(ProductoRespuesta.desde(producto));
    }

    @Operation(summary = "Consultar un producto",
            description = "Devuelve activos e inactivos. Error: 404 no existe.")
    @GetMapping("/{codigo}")
    ProductoRespuesta consultar(@PathVariable String codigo) {
        return ProductoRespuesta.desde(servicio.consultar(codigo));
    }

    @Operation(summary = "Listar productos por páginas",
            description = "Sin filtro de estado, solo muestra los activos. Error: 400 filtro no válido.")
    @GetMapping
    Pagina<ProductoRespuesta> listar(
            @RequestParam(required = false) TipoProducto tipo,
            @RequestParam(required = false) EstadoProducto estado,
            @RequestParam(required = false) BigDecimal tasaMin,
            @RequestParam(required = false) BigDecimal tasaMax,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        FiltroProductos filtro = new FiltroProductos(tipo, estado, tasaMin, tasaMax);
        return servicio.listar(filtro, page, size).convertir(ProductoRespuesta::desde);
    }

    @Operation(summary = "Actualizar un producto",
            description = "Errores: 400 dato no válido, 404 no existe, 409 inactivo, 422 regla del banco incumplida.")
    @PutMapping("/{codigo}")
    ProductoRespuesta actualizar(@PathVariable String codigo, @Valid @RequestBody ActualizarProductoPeticion peticion) {
        return ProductoRespuesta.desde(servicio.actualizar(codigo, peticion.datos()));
    }

    @Operation(summary = "Desactivar un producto",
            description = "Avisa a solicitudes. Errores: 404 no existe, 503 RabbitMQ no responde y sigue activo.")
    @PostMapping("/{codigo}/desactivar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void desactivar(@PathVariable String codigo) {
        servicio.desactivar(codigo);
    }
}

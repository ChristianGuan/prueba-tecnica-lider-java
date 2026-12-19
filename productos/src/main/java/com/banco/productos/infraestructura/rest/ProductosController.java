package com.banco.productos.infraestructura.rest;

import java.math.BigDecimal;
import java.net.URI;

import com.banco.productos.aplicacion.ServicioProductos;
import com.banco.productos.aplicacion.puertos.FiltroProductos;
import com.banco.productos.aplicacion.puertos.Pagina;
import com.banco.productos.dominio.EstadoProducto;
import com.banco.productos.dominio.Producto;
import com.banco.productos.dominio.TipoProducto;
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
@RestController
@RequestMapping("/api/v1/productos")
class ProductosController {

    private final ServicioProductos servicio;

    ProductosController(ServicioProductos servicio) {
        this.servicio = servicio;
    }

    @PostMapping
    ResponseEntity<ProductoRespuesta> registrar(@Valid @RequestBody RegistrarProductoPeticion peticion) {
        Producto producto = servicio.registrar(peticion.codigo(), peticion.datos(), peticion.estado());
        URI ubicacion = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{codigo}").buildAndExpand(producto.codigo()).encode().toUri();
        return ResponseEntity.created(ubicacion).body(ProductoRespuesta.desde(producto));
    }

    @GetMapping("/{codigo}")
    ProductoRespuesta consultar(@PathVariable String codigo) {
        return ProductoRespuesta.desde(servicio.consultar(codigo));
    }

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

    @PutMapping("/{codigo}")
    ProductoRespuesta actualizar(@PathVariable String codigo, @Valid @RequestBody ActualizarProductoPeticion peticion) {
        return ProductoRespuesta.desde(servicio.actualizar(codigo, peticion.datos()));
    }

    @PostMapping("/{codigo}/desactivar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void desactivar(@PathVariable String codigo) {
        servicio.desactivar(codigo);
    }
}

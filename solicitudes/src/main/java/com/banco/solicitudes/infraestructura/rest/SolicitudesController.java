package com.banco.solicitudes.infraestructura.rest;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.banco.solicitudes.aplicacion.ServicioSolicitudes;
import com.banco.solicitudes.dominio.Solicitud;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Traduce HTTP a casos de uso y al revés. No contiene reglas. */
@Tag(name = "Solicitudes")
@RestController
@RequestMapping("/api/v1/solicitudes")
class SolicitudesController {

    private final ServicioSolicitudes servicio;

    SolicitudesController(ServicioSolicitudes servicio) {
        this.servicio = servicio;
    }

    /** Responde 201 también si queda rechazada: la solicitud se guardó y se puede consultar. */
    @Operation(summary = "Crear una solicitud",
            description = "Queda PENDIENTE, o RECHAZADA con su motivo. "
                    + "Errores: 400 dato no válido, 409 ya hay una pendiente, 503 productos no responde.")
    @ApiResponse(responseCode = "201")
    @PostMapping
    ResponseEntity<SolicitudRespuesta> crear(@Valid @RequestBody CrearSolicitudPeticion peticion) {
        Solicitud solicitud = servicio.crear(peticion.documentoCliente(), peticion.codigoProducto(),
                peticion.montoInicial(), peticion.moneda());
        URI ubicacion = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(solicitud.id()).toUri();
        return ResponseEntity.created(ubicacion).body(SolicitudRespuesta.desde(solicitud));
    }

    @Operation(summary = "Aprobar una solicitud pendiente",
            description = "Errores: 404 no existe, 409 no está pendiente o el producto ya no está activo, "
                    + "503 productos no responde.")
    @PostMapping("/{id}/aprobar")
    SolicitudRespuesta aprobar(@PathVariable UUID id) {
        return SolicitudRespuesta.desde(servicio.aprobar(id));
    }

    @Operation(summary = "Consultar una solicitud",
            description = "Error: 404 no existe.")
    @GetMapping("/{id}")
    SolicitudRespuesta consultar(@PathVariable UUID id) {
        return SolicitudRespuesta.desde(servicio.consultar(id));
    }

    @Operation(summary = "Listar las solicitudes de un cliente",
            description = "Error: 400 falta el documento.")
    @GetMapping
    List<SolicitudRespuesta> listar(@RequestParam @NotBlank String documentoCliente) {
        return servicio.listarPorCliente(documentoCliente).stream().map(SolicitudRespuesta::desde).toList();
    }
}

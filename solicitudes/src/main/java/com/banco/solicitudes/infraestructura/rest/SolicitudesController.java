package com.banco.solicitudes.infraestructura.rest;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.banco.solicitudes.aplicacion.ServicioSolicitudes;
import com.banco.solicitudes.dominio.Solicitud;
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
@RestController
@RequestMapping("/api/v1/solicitudes")
class SolicitudesController {

    private final ServicioSolicitudes servicio;

    SolicitudesController(ServicioSolicitudes servicio) {
        this.servicio = servicio;
    }

    /** Responde 201 también si queda rechazada: la solicitud se guardó y se puede consultar. */
    @PostMapping
    ResponseEntity<SolicitudRespuesta> crear(@Valid @RequestBody CrearSolicitudPeticion peticion) {
        Solicitud solicitud = servicio.crear(peticion.documentoCliente(), peticion.codigoProducto(),
                peticion.montoInicial(), peticion.moneda());
        URI ubicacion = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(solicitud.id()).toUri();
        return ResponseEntity.created(ubicacion).body(SolicitudRespuesta.desde(solicitud));
    }

    @PostMapping("/{id}/aprobar")
    SolicitudRespuesta aprobar(@PathVariable UUID id) {
        return SolicitudRespuesta.desde(servicio.aprobar(id));
    }

    @GetMapping("/{id}")
    SolicitudRespuesta consultar(@PathVariable UUID id) {
        return SolicitudRespuesta.desde(servicio.consultar(id));
    }

    @GetMapping
    List<SolicitudRespuesta> listar(@RequestParam @NotBlank String documentoCliente) {
        return servicio.listarPorCliente(documentoCliente).stream().map(SolicitudRespuesta::desde).toList();
    }
}

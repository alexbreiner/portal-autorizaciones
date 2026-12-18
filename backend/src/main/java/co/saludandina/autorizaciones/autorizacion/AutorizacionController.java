package co.saludandina.autorizaciones.autorizacion;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Capa HTTP delgada: traduce el contrato y delega en el servicio.
 * Un rechazo de negocio es un recurso creado (201, estado RECHAZADA), no un error HTTP.
 */
@RestController
public class AutorizacionController {

    private final AutorizacionService servicio;

    public AutorizacionController(AutorizacionService servicio) {
        this.servicio = servicio;
    }

    @PostMapping("/autorizaciones")
    public ResponseEntity<RespuestaRadicacion> radicar(
            @RequestHeader(name = "Idempotency-Key", required = false) String claveIdempotencia,
            @RequestBody SolicitudAutorizacion solicitud) {
        AutorizacionService.Resultado r = servicio.radicar(solicitud, claveIdempotencia);
        if (r.reproducida()) {
            return ResponseEntity.ok().header("Idempotent-Replayed", "true").body(r.respuesta());
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(r.respuesta());
    }

    @GetMapping("/afiliados/{afiliadoId}/autorizaciones")
    public HistorialAfiliado historial(@PathVariable String afiliadoId,
                                       @RequestParam(required = false) String cursor,
                                       @RequestParam(required = false) Integer limite) {
        return servicio.historial(afiliadoId, cursor, limite);
    }
}

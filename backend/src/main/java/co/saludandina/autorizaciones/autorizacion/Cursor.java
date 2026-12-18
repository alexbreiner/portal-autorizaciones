package co.saludandina.autorizaciones.autorizacion;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import co.saludandina.autorizaciones.comun.ErrorCampo;
import co.saludandina.autorizaciones.comun.ValidacionException;

/** Cursor opaco para el cliente: posición (fecha_solicitud, id) de la última fila entregada. */
record Cursor(Instant fechaSolicitud, long id) {

    String codificar() {
        String crudo = fechaSolicitud.toString() + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(crudo.getBytes(StandardCharsets.UTF_8));
    }

    static Cursor decodificar(String valor) {
        try {
            String crudo = new String(Base64.getUrlDecoder().decode(valor), StandardCharsets.UTF_8);
            String[] partes = crudo.split("\\|");
            return new Cursor(Instant.parse(partes[0]), Long.parseLong(partes[1]));
        } catch (RuntimeException e) {
            throw new ValidacionException(List.of(new ErrorCampo("cursor", "El cursor no es válido.")));
        }
    }
}

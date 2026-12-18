package co.saludandina.autorizaciones.autorizacion;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import co.saludandina.autorizaciones.afiliado.EstadoAfiliado;

/** Respuesta de GET /afiliados/{id}/autorizaciones: datos mínimos del afiliado + una página del historial. */
public record HistorialAfiliado(AfiliadoResumen afiliado, List<Item> autorizaciones, String siguienteCursor) {

    public record AfiliadoResumen(String id, String nombre, String tipoDocumento, String documentoEnmascarado,
                                  String plan, EstadoAfiliado estado) {
    }

    public record Item(String id, OffsetDateTime fechaSolicitud, String cups, String descripcionServicio,
                       EstadoAutorizacion estado, String motivo, LocalDate vigenteHasta) {
    }
}

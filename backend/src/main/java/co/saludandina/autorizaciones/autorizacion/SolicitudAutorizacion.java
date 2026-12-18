package co.saludandina.autorizaciones.autorizacion;

import java.time.LocalDate;

/** Cuerpo de POST /autorizaciones (JSON en snake_case). La validación la hace ValidadorSolicitud. */
public record SolicitudAutorizacion(String afiliadoId, String cups, String codigoDiagnostico,
                                    LocalDate fechaProgramada, Long valorEstimado, String observaciones) {

    @Override
    public String toString() {
        // Nunca exponer diagnóstico ni observaciones (texto libre que puede tener datos clínicos) en logs.
        return "SolicitudAutorizacion[afiliadoId=" + afiliadoId + ", cups=" + cups + ", fechaProgramada="
                + fechaProgramada + ", valorEstimado=" + valorEstimado + "]";
    }
}

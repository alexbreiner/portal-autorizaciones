package co.saludandina.autorizaciones.autorizacion;

import java.time.LocalDate;

public record RespuestaRadicacion(String id, EstadoAutorizacion estado, String motivo, LocalDate vigenteHasta) {

    static RespuestaRadicacion de(Autorizacion a) {
        return new RespuestaRadicacion(a.codigoPublico(), a.getEstado(), a.getMotivo(), a.getVigenteHasta());
    }
}

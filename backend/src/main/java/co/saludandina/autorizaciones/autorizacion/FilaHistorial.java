package co.saludandina.autorizaciones.autorizacion;

import java.time.Instant;
import java.time.LocalDate;

/** Proyección del historial: solo las columnas que la pantalla necesita (nunca el diagnóstico). */
public record FilaHistorial(Long id, Instant fechaSolicitud, String cups, EstadoAutorizacion estado,
                            String motivo, LocalDate vigenteHasta) {
}

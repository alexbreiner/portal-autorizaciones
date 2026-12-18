package co.saludandina.autorizaciones.autorizacion;

import java.time.LocalDate;

/**
 * Resultado de aplicar las reglas del plan.
 *
 * @param auditoriaPosterior urgencia aprobada por norma cuyo valor supera el tope: se presta ya y se revisa después.
 */
public record Decision(EstadoAutorizacion estado, String motivo, LocalDate vigenteHasta, boolean auditoriaPosterior) {
}

package co.saludandina.autorizaciones.autorizacion;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

import co.saludandina.autorizaciones.afiliado.EstadoAfiliado;
import co.saludandina.autorizaciones.catalogo.TipoServicio;

/**
 * Reglas del plan para decidir el estado de una solicitud. Función pura: sin base de datos ni reloj,
 * para probarla con una tabla de casos.
 *
 * Orden de evaluación (el orden importa):
 * 1. RETIRADO: siempre se rechaza, incluso urgencias (no hay plan vigente).
 * 2. URGENCIA: se aprueba aunque esté EN_MORA o en carencia (norma de atención inicial de urgencias).
 *    Si supera el tope, NO espera auditoría previa: se aprueba y se marca para auditoría posterior.
 * 3. EN_MORA: cobertura suspendida para servicios programados.
 * 4. Carencia: los programados exigen 90 días de antigüedad, contados hasta la fecha programada.
 * 5. Valor estimado > 6.000.000: pendiente de auditoría médica.
 * 6. Si nada aplica: aprobada, vigente 30 días desde la fecha programada.
 */
public final class ReglasElegibilidad {

    public static final int DIAS_CARENCIA = 90;
    public static final long TOPE_AUDITORIA = 6_000_000L;
    public static final int DIAS_VIGENCIA = 30;

    private static final DateTimeFormatter FECHA_LEGIBLE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private ReglasElegibilidad() {
    }

    public static Decision evaluar(EstadoAfiliado estadoAfiliado, LocalDate fechaIngreso, TipoServicio tipoServicio,
                                   LocalDate fechaProgramada, long valorEstimado) {
        if (estadoAfiliado == EstadoAfiliado.RETIRADO) {
            return rechazada("El afiliado está retirado del plan y no tiene cobertura para nuevas autorizaciones.");
        }
        if (tipoServicio == TipoServicio.URGENCIA) {
            return new Decision(EstadoAutorizacion.APROBADA, null, vigencia(fechaProgramada),
                    valorEstimado > TOPE_AUDITORIA);
        }
        if (estadoAfiliado == EstadoAfiliado.EN_MORA) {
            return rechazada("La cobertura está suspendida porque la cuota del plan no está al día. "
                    + "Cuando se ponga al día puede radicar de nuevo la solicitud.");
        }
        long antiguedad = ChronoUnit.DAYS.between(fechaIngreso, fechaProgramada);
        if (antiguedad < DIAS_CARENCIA) {
            LocalDate desde = fechaIngreso.plusDays(DIAS_CARENCIA);
            return rechazada("Este servicio requiere " + DIAS_CARENCIA + " días de antigüedad en el plan y en la fecha "
                    + "programada el afiliado tendrá " + antiguedad + ". Podrá autorizarse para fechas desde el "
                    + desde.format(FECHA_LEGIBLE) + ".");
        }
        if (valorEstimado > TOPE_AUDITORIA) {
            return new Decision(EstadoAutorizacion.PENDIENTE_AUDITORIA,
                    "El valor estimado supera $6.000.000; un médico auditor debe revisar la solicitud antes de aprobarla.",
                    null, false);
        }
        return new Decision(EstadoAutorizacion.APROBADA, null, vigencia(fechaProgramada), false);
    }

    private static LocalDate vigencia(LocalDate fechaProgramada) {
        return fechaProgramada.plusDays(DIAS_VIGENCIA);
    }

    private static Decision rechazada(String motivo) {
        return new Decision(EstadoAutorizacion.RECHAZADA, motivo, null, false);
    }
}

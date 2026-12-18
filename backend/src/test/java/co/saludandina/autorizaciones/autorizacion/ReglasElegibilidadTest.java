package co.saludandina.autorizaciones.autorizacion;

import static co.saludandina.autorizaciones.afiliado.EstadoAfiliado.ACTIVO;
import static co.saludandina.autorizaciones.afiliado.EstadoAfiliado.EN_MORA;
import static co.saludandina.autorizaciones.afiliado.EstadoAfiliado.RETIRADO;
import static co.saludandina.autorizaciones.autorizacion.EstadoAutorizacion.APROBADA;
import static co.saludandina.autorizaciones.autorizacion.EstadoAutorizacion.PENDIENTE_AUDITORIA;
import static co.saludandina.autorizaciones.autorizacion.EstadoAutorizacion.RECHAZADA;
import static co.saludandina.autorizaciones.catalogo.TipoServicio.PROGRAMADO;
import static co.saludandina.autorizaciones.catalogo.TipoServicio.URGENCIA;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.stream.Stream;

import co.saludandina.autorizaciones.afiliado.EstadoAfiliado;
import co.saludandina.autorizaciones.catalogo.TipoServicio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Tabla de casos de la regla del plan, incluidos los bordes (carencia día 89/90, tope exacto). */
class ReglasElegibilidadTest {

    private static final LocalDate ANTIGUO = LocalDate.of(2019, 3, 1);
    private static final LocalDate PROGRAMADA = LocalDate.of(2026, 11, 25);
    // Ingreso de AF-20517 (2026-10-02): 90 días se cumplen el 2026-12-31
    private static final LocalDate INGRESO_RECIENTE = LocalDate.of(2026, 10, 2);

    static Stream<Arguments> casos() {
        return Stream.of(
                // descripción, estado afiliado, ingreso, tipo, fecha programada, valor, estado esperado
                Arguments.of("activo, programado, valor normal", ACTIVO, ANTIGUO, PROGRAMADO, PROGRAMADA, 240_000L, APROBADA),
                Arguments.of("retirado, programado", RETIRADO, ANTIGUO, PROGRAMADO, PROGRAMADA, 240_000L, RECHAZADA),
                Arguments.of("retirado, urgencia: sin plan no hay excepción", RETIRADO, ANTIGUO, URGENCIA, PROGRAMADA, 240_000L, RECHAZADA),
                Arguments.of("en mora, programado", EN_MORA, ANTIGUO, PROGRAMADO, PROGRAMADA, 240_000L, RECHAZADA),
                Arguments.of("en mora, urgencia: se autoriza por norma", EN_MORA, ANTIGUO, URGENCIA, PROGRAMADA, 240_000L, APROBADA),
                Arguments.of("carencia, programado (54 días)", ACTIVO, INGRESO_RECIENTE, PROGRAMADO, PROGRAMADA, 240_000L, RECHAZADA),
                Arguments.of("carencia, urgencia: se autoriza por norma", ACTIVO, INGRESO_RECIENTE, URGENCIA, PROGRAMADA, 240_000L, APROBADA),
                Arguments.of("carencia día 89", ACTIVO, INGRESO_RECIENTE, PROGRAMADO, INGRESO_RECIENTE.plusDays(89), 240_000L, RECHAZADA),
                Arguments.of("carencia día 90", ACTIVO, INGRESO_RECIENTE, PROGRAMADO, INGRESO_RECIENTE.plusDays(90), 240_000L, APROBADA),
                Arguments.of("tope exacto 6.000.000", ACTIVO, ANTIGUO, PROGRAMADO, PROGRAMADA, 6_000_000L, APROBADA),
                Arguments.of("tope + 1", ACTIVO, ANTIGUO, PROGRAMADO, PROGRAMADA, 6_000_001L, PENDIENTE_AUDITORIA),
                Arguments.of("en mora y sobre el tope: la mora gana", EN_MORA, ANTIGUO, PROGRAMADO, PROGRAMADA, 9_000_000L, RECHAZADA),
                Arguments.of("carencia y sobre el tope: la carencia gana", ACTIVO, INGRESO_RECIENTE, PROGRAMADO, PROGRAMADA, 9_000_000L, RECHAZADA),
                Arguments.of("urgencia sobre el tope: no espera auditoría previa", ACTIVO, ANTIGUO, URGENCIA, PROGRAMADA, 9_000_000L, APROBADA)
        );
    }

    @ParameterizedTest(name = "{0} -> {6}")
    @MethodSource("casos")
    void decideElEstadoSegunLasReglasDelPlan(String caso, EstadoAfiliado estado, LocalDate ingreso, TipoServicio tipo,
                                             LocalDate programada, long valor, EstadoAutorizacion esperado) {
        Decision d = ReglasElegibilidad.evaluar(estado, ingreso, tipo, programada, valor);

        assertThat(d.estado()).isEqualTo(esperado);
        if (esperado == APROBADA) {
            assertThat(d.vigenteHasta()).isEqualTo(programada.plusDays(30));
            assertThat(d.motivo()).isNull();
        } else {
            assertThat(d.vigenteHasta()).isNull();
            assertThat(d.motivo()).isNotBlank();
        }
    }

    @Test
    void urgenciaSobreElTopeQuedaMarcadaParaAuditoriaPosterior() {
        assertThat(ReglasElegibilidad.evaluar(ACTIVO, ANTIGUO, URGENCIA, PROGRAMADA, 9_000_000L).auditoriaPosterior()).isTrue();
        assertThat(ReglasElegibilidad.evaluar(ACTIVO, ANTIGUO, URGENCIA, PROGRAMADA, 6_000_000L).auditoriaPosterior()).isFalse();
    }

    @Test
    void elMotivoDeCarenciaDiceDesdeCuandoSePuedeAutorizar() {
        Decision d = ReglasElegibilidad.evaluar(ACTIVO, INGRESO_RECIENTE, PROGRAMADO, PROGRAMADA, 240_000L);
        assertThat(d.motivo()).contains("54").contains("31/12/2026");
    }
}

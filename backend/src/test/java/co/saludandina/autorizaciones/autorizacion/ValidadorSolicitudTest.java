package co.saludandina.autorizaciones.autorizacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import co.saludandina.autorizaciones.catalogo.ReglasSolicitud;
import co.saludandina.autorizaciones.comun.ErrorCampo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ValidadorSolicitudTest {

    private static final LocalDate HOY = LocalDate.of(2026, 11, 18);
    private static final String CLAVE = "3f2b6c1e-0d4a-4e57-9a51-2b1f7c9d8e10";
    private final ValidadorSolicitud validador = new ValidadorSolicitud(new ReglasSolicitud());

    private static SolicitudAutorizacion valida() {
        return new SolicitudAutorizacion("AF-10233", "881602", "K80.2", LocalDate.of(2026, 11, 25), 240_000L, "texto libre");
    }

    private List<String> camposConError(SolicitudAutorizacion s) {
        return validador.validar(s, CLAVE, HOY).stream().map(ErrorCampo::campo).toList();
    }

    @Test
    void solicitudValidaNoTieneErrores() {
        assertThat(validador.validar(valida(), CLAVE, HOY)).isEmpty();
    }

    @Test
    void reportaTodosLosCamposObligatoriosALaVez() {
        SolicitudAutorizacion vacia = new SolicitudAutorizacion(null, " ", null, null, null, null);
        assertThat(validador.validar(vacia, null, HOY)).extracting(ErrorCampo::campo).containsExactlyInAnyOrder(
                "Idempotency-Key", "afiliado_id", "cups", "codigo_diagnostico", "fecha_programada", "valor_estimado");
    }

    @ParameterizedTest
    @ValueSource(strings = {"K80", "K80.2", "N18.69", "Z00.0"})
    void aceptaDiagnosticosCie10(String codigo) {
        assertThat(camposConError(new SolicitudAutorizacion("AF-10233", "881602", codigo, HOY, 1L, null))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"k80.2", "K8", "K80.", "K80.123", "80.2", "KK0.2", "K80,2", " K80"})
    void rechazaDiagnosticosFueraDeFormato(String codigo) {
        assertThat(camposConError(new SolicitudAutorizacion("AF-10233", "881602", codigo, HOY, 1L, null)))
                .containsExactly("codigo_diagnostico");
    }

    @Test
    void cupsDebeEstarEnElCatalogo() {
        assertThat(camposConError(new SolicitudAutorizacion("AF-10233", "999999", "K80", HOY, 1L, null))).containsExactly("cups");
    }

    @Test
    void fechaProgramadaEntreHoyYCientoOchentaDias() {
        assertThat(camposConError(new SolicitudAutorizacion("AF-10233", "881602", "K80", HOY, 1L, null))).isEmpty();
        assertThat(camposConError(new SolicitudAutorizacion("AF-10233", "881602", "K80", HOY.plusDays(180), 1L, null))).isEmpty();
        assertThat(camposConError(new SolicitudAutorizacion("AF-10233", "881602", "K80", HOY.minusDays(1), 1L, null))).containsExactly("fecha_programada");
        assertThat(camposConError(new SolicitudAutorizacion("AF-10233", "881602", "K80", HOY.plusDays(181), 1L, null))).containsExactly("fecha_programada");
    }

    @Test
    void valorEstimadoEntreUnoYQuinientosMillones() {
        assertThat(camposConError(new SolicitudAutorizacion("AF-10233", "881602", "K80", HOY, 500_000_000L, null))).isEmpty();
        assertThat(camposConError(new SolicitudAutorizacion("AF-10233", "881602", "K80", HOY, 0L, null))).containsExactly("valor_estimado");
        assertThat(camposConError(new SolicitudAutorizacion("AF-10233", "881602", "K80", HOY, 500_000_001L, null))).containsExactly("valor_estimado");
    }

    @Test
    void observacionesMaximoQuinientosCaracteres() {
        assertThat(camposConError(new SolicitudAutorizacion("AF-10233", "881602", "K80", HOY, 1L, "a".repeat(500)))).isEmpty();
        assertThat(camposConError(new SolicitudAutorizacion("AF-10233", "881602", "K80", HOY, 1L, "a".repeat(501)))).containsExactly("observaciones");
    }

    @Test
    void laClaveDeIdempotenciaDebeTenerFormatoSeguro() {
        assertThat(validador.validar(valida(), "corta", HOY)).extracting(ErrorCampo::campo).containsExactly("Idempotency-Key");
    }
}

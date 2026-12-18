package co.saludandina.autorizaciones.autorizacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Pruebas de integración de los dos endpoints con la base H2 y las migraciones reales. Hoy = 18/11/2026. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class AutorizacionApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    private static String cuerpo(String afiliado, String cups, String fecha, long valor) {
        return """
                {"afiliado_id":"%s","cups":"%s","codigo_diagnostico":"K80.2","fecha_programada":"%s",
                 "valor_estimado":%d,"observaciones":"texto libre"}
                """.formatted(afiliado, cups, fecha, valor);
    }

    private ResultActions radicar(String cuerpo, String clave) throws Exception {
        var req = post("/autorizaciones").contentType(MediaType.APPLICATION_JSON).content(cuerpo);
        if (clave != null) {
            req.header("Idempotency-Key", clave);
        }
        return mvc.perform(req);
    }

    private static String clave() {
        return UUID.randomUUID().toString();
    }

    // ---------- POST: reglas de negocio ----------

    @Test
    void apruebaUnServicioProgramadoConVigenciaDeTreintaDias() throws Exception {
        radicar(cuerpo("AF-10233", "881602", "2026-11-25", 240000), clave())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(org.hamcrest.Matchers.startsWith("AUT-")))
                .andExpect(jsonPath("$.estado").value("APROBADA"))
                .andExpect(jsonPath("$.motivo").value(nullValue()))
                .andExpect(jsonPath("$.vigente_hasta").value("2026-12-25"));
    }

    @Test
    void urgenciaDeAfiliadoEnMoraSeAprueba() throws Exception {
        radicar(cuerpo("AF-30122", "890701", "2026-11-18", 450000), clave())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("APROBADA"));
    }

    @Test
    void programadoDeAfiliadoEnMoraSeRechazaConMotivoYQuedaRegistrado() throws Exception {
        radicar(cuerpo("AF-30122", "881602", "2026-11-25", 240000), clave())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("RECHAZADA"))
                .andExpect(jsonPath("$.motivo").value(org.hamcrest.Matchers.containsString("cuota")));

        mvc.perform(get("/afiliados/AF-30122/autorizaciones"))
                .andExpect(jsonPath("$.autorizaciones[0].estado").value("RECHAZADA"));
    }

    @Test
    void programadoEnCarenciaSeRechaza() throws Exception {
        radicar(cuerpo("AF-20517", "890201", "2026-11-25", 120000), clave())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("RECHAZADA"))
                .andExpect(jsonPath("$.motivo").value(org.hamcrest.Matchers.containsString("90 días")));
    }

    @Test
    void afiliadoRetiradoSeRechazaInclusoEnUrgencias() throws Exception {
        radicar(cuerpo("AF-40211", "890701", "2026-11-18", 300000), clave())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("RECHAZADA"));
    }

    @Test
    void valorSobreElTopeQuedaPendienteDeAuditoria() throws Exception {
        radicar(cuerpo("AF-88412", "551101", "2026-12-01", 6000001), clave())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("PENDIENTE_AUDITORIA"))
                .andExpect(jsonPath("$.vigente_hasta").value(nullValue()));
    }

    // ---------- POST: validación y errores ----------

    @Test
    void afiliadoInexistenteDevuelve404() throws Exception {
        radicar(cuerpo("AF-00000", "881602", "2026-11-25", 240000), clave())
                .andExpect(status().isNotFound());
    }

    @Test
    void erroresDeValidacionDevuelven400PorCampo() throws Exception {
        String malo = """
                {"afiliado_id":"AF-10233","cups":"000000","codigo_diagnostico":"k80","fecha_programada":"2026-11-17",
                 "valor_estimado":0,"observaciones":null}
                """;
        radicar(malo, clave())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores", hasSize(4)))
                .andExpect(jsonPath("$.errores[*].campo").value(org.hamcrest.Matchers.containsInAnyOrder(
                        "cups", "codigo_diagnostico", "fecha_programada", "valor_estimado")));
    }

    @Test
    void valorConDecimalesEsErrorDeCampoSinEcoDelValor() throws Exception {
        String malo = cuerpo("AF-10233", "881602", "2026-11-25", 1).replace("\"valor_estimado\":1", "\"valor_estimado\":240000.5");
        radicar(malo, clave())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores[0].campo").value("valor_estimado"));
    }

    @Test
    void sinClaveDeIdempotenciaDevuelve400() throws Exception {
        radicar(cuerpo("AF-10233", "881602", "2026-11-25", 240000), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores[0].campo").value("Idempotency-Key"));
    }

    // ---------- POST: idempotencia (incidente de duplicados) ----------

    @Test
    void reintentoConLaMismaClaveNoDuplica() throws Exception {
        String c = clave();
        String body = cuerpo("AF-88412", "399501", "2026-11-20", 350000);
        String primera = radicar(body, c).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String segunda = radicar(body, c).andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andReturn().getResponse().getContentAsString();

        assertThat(json.readTree(segunda).get("id")).isEqualTo(json.readTree(primera).get("id"));
    }

    @Test
    void mismoServicioConOtraClaveSiSeAutoriza() throws Exception {
        // Hemodiálisis tres veces por semana: no hay restricción única por afiliado + cups.
        String body = cuerpo("AF-88412", "399501", "2026-11-20", 350000);
        String a = radicar(body, clave()).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String b = radicar(body, clave()).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(a).get("id")).isNotEqualTo(json.readTree(b).get("id"));
    }

    @Test
    void mismaClaveConOtrosDatosDevuelve409() throws Exception {
        String c = clave();
        radicar(cuerpo("AF-10233", "881602", "2026-11-25", 240000), c).andExpect(status().isCreated());
        radicar(cuerpo("AF-10233", "881602", "2026-11-25", 999999), c).andExpect(status().isConflict());
    }

    // ---------- GET: historial paginado y minimización de datos ----------

    @Test
    void historialPaginadoConDocumentoEnmascaradoYSinDiagnostico() throws Exception {
        String r = mvc.perform(get("/afiliados/AF-88412/autorizaciones"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.afiliado.nombre").value("Héctor Lasso Rueda"))
                .andExpect(jsonPath("$.afiliado.documento_enmascarado").value("****9002"))
                .andExpect(jsonPath("$.autorizaciones", hasSize(AutorizacionService.LIMITE_POR_DEFECTO)))
                .andExpect(jsonPath("$.autorizaciones[0].descripcion_servicio").exists())
                .andReturn().getResponse().getContentAsString();

        assertThat(r).doesNotContain("16789002").doesNotContain("codigo_diagnostico").doesNotContain("N18.6");
        assertThat(json.readTree(r).get("siguiente_cursor").isNull()).isFalse();
    }

    @Test
    void elCursorRecorreElHistorialDeMasRecienteAMasAntiguoSinRepetir() throws Exception {
        JsonNode p1 = json.readTree(mvc.perform(get("/afiliados/AF-88412/autorizaciones").param("limite", "50"))
                .andReturn().getResponse().getContentAsString());
        JsonNode p2 = json.readTree(mvc.perform(get("/afiliados/AF-88412/autorizaciones").param("limite", "50")
                .param("cursor", p1.get("siguiente_cursor").asText())).andReturn().getResponse().getContentAsString());

        String ultimaP1 = p1.get("autorizaciones").get(49).get("fecha_solicitud").asText();
        String primeraP2 = p2.get("autorizaciones").get(0).get("fecha_solicitud").asText();
        assertThat(java.time.OffsetDateTime.parse(primeraP2)).isBefore(java.time.OffsetDateTime.parse(ultimaP1));
        assertThat(p2.get("autorizaciones").get(0).get("id")).isNotEqualTo(p1.get("autorizaciones").get(49).get("id"));
    }

    @Test
    void limiteFueraDeRangoYCursorInvalidoDevuelven400() throws Exception {
        mvc.perform(get("/afiliados/AF-88412/autorizaciones").param("limite", "500")).andExpect(status().isBadRequest());
        mvc.perform(get("/afiliados/AF-88412/autorizaciones").param("cursor", "basura")).andExpect(status().isBadRequest());
    }

    @Test
    void historialDeAfiliadoInexistenteDevuelve404() throws Exception {
        mvc.perform(get("/afiliados/AF-00000/autorizaciones")).andExpect(status().isNotFound());
    }

    @Test
    void losRegistrosNoContienenDiagnosticoNiDocumento(CapturedOutput salida) throws Exception {
        radicar(cuerpo("AF-10233", "881602", "2026-11-25", 240000).replace("K80.2", "C50.9"), clave())
                .andExpect(status().isCreated());
        assertThat(salida.getAll()).contains("Autorización radicada").doesNotContain("C50.9").doesNotContain("1032456789");
    }
}

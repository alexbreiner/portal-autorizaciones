package co.saludandina.autorizaciones.autorizacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

/**
 * Verificación no funcional medida sobre HTTP real (servidor embebido), con AF-88412 sembrado con 5.000
 * autorizaciones (db/carga-local). Metas de la sección 6 del enunciado:
 * GET p95 < 300 ms y respuesta < 100 KB; POST p95 < 200 ms con 20 usuarios concurrentes.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class RendimientoTest {

    private static final int CALENTAMIENTO = 30;
    private static final int MUESTRAS = 300;

    @LocalServerPort
    private int puerto;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void getDelAfiliadoConCincoMilAutorizaciones() throws Exception {
        URI uri = URI.create("http://localhost:" + puerto + "/afiliados/AF-88412/autorizaciones");
        HttpRequest req = HttpRequest.newBuilder(uri).GET().build();
        for (int i = 0; i < CALENTAMIENTO; i++) {
            http.send(req, HttpResponse.BodyHandlers.ofByteArray());
        }
        List<Long> tiempos = new ArrayList<>();
        int bytes = 0;
        for (int i = 0; i < MUESTRAS; i++) {
            long t0 = System.nanoTime();
            HttpResponse<byte[]> r = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
            tiempos.add((System.nanoTime() - t0) / 1_000_000);
            assertThat(r.statusCode()).isEqualTo(200);
            bytes = r.body().length;
        }
        long p95 = percentil95(tiempos);
        System.out.printf("RENDIMIENTO GET AF-88412 (5.000 filas): p95=%d ms, tamaño=%d bytes, muestras=%d%n", p95, bytes, MUESTRAS);
        assertThat(p95).isLessThan(300);
        assertThat(bytes).isLessThan(100 * 1024);
    }

    @Test
    void postConVeinteUsuariosConcurrentes() throws Exception {
        URI uri = URI.create("http://localhost:" + puerto + "/autorizaciones");
        String body = """
                {"afiliado_id":"AF-88412","cups":"399501","codigo_diagnostico":"N18.6","fecha_programada":"2026-11-20","valor_estimado":350000}
                """;
        Callable<Long> unaRadicacion = () -> {
            HttpRequest req = HttpRequest.newBuilder(uri)
                    .header("Content-Type", "application/json")
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            long t0 = System.nanoTime();
            HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
            long ms = (System.nanoTime() - t0) / 1_000_000;
            assertThat(r.statusCode()).isEqualTo(201);
            return ms;
        };

        ExecutorService usuarios = Executors.newFixedThreadPool(20);
        try {
            for (int i = 0; i < CALENTAMIENTO; i++) {
                unaRadicacion.call();
            }
            List<Future<Long>> futuros = new ArrayList<>();
            for (int i = 0; i < 400; i++) {
                futuros.add(usuarios.submit(unaRadicacion));
            }
            List<Long> tiempos = new ArrayList<>();
            for (Future<Long> f : futuros) {
                tiempos.add(f.get());
            }
            long p95 = percentil95(tiempos);
            System.out.printf("RENDIMIENTO POST 20 concurrentes: p95=%d ms, muestras=%d%n", p95, tiempos.size());
            assertThat(p95).isLessThan(200);
        } finally {
            usuarios.shutdown();
        }
    }

    private static long percentil95(List<Long> tiempos) {
        List<Long> ordenados = new ArrayList<>(tiempos);
        Collections.sort(ordenados);
        return ordenados.get((int) Math.ceil(ordenados.size() * 0.95) - 1);
    }
}

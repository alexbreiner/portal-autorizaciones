package co.saludandina.autorizaciones.comun;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Todas las fechas de negocio (hoy, vigencias, carencia) se calculan en America/Bogota.
 * El reloj es inyectable para que las pruebas fijen "hoy" (18/11/2026, fecha de los ejemplos).
 */
@Configuration
public class RelojConfig {

    public static final ZoneId ZONA_NEGOCIO = ZoneId.of("America/Bogota");

    @Bean
    Clock reloj(@Value("${app.reloj.fijo:}") String fijo) {
        if (fijo == null || fijo.isBlank()) {
            return Clock.system(ZONA_NEGOCIO);
        }
        return Clock.fixed(OffsetDateTime.parse(fijo).toInstant(), ZONA_NEGOCIO);
    }
}

package co.saludandina.autorizaciones.catalogo;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.stereotype.Component;

/**
 * Reglas de entrada y catálogo CUPS leídos de contrato/reglas-solicitud.json,
 * el mismo archivo que usa el cliente Angular. Así ambas capas validan igual.
 */
@Component
public class ReglasSolicitud {

    private static final String RECURSO = "/contrato/reglas-solicitud.json";

    private final Pattern patronDiagnostico;
    private final long valorMinimo;
    private final long valorMaximo;
    private final int observacionesMaximo;
    private final int diasMaximosFechaProgramada;
    private final Map<String, ServicioSalud> catalogo;

    public ReglasSolicitud() {
        this(cargar());
    }

    ReglasSolicitud(Archivo archivo) {
        this.patronDiagnostico = Pattern.compile(archivo.codigoDiagnosticoPatron());
        this.valorMinimo = archivo.valorEstimadoMinimo();
        this.valorMaximo = archivo.valorEstimadoMaximo();
        this.observacionesMaximo = archivo.observacionesMaximo();
        this.diasMaximosFechaProgramada = archivo.diasMaximosFechaProgramada();
        Map<String, ServicioSalud> mapa = new LinkedHashMap<>();
        archivo.catalogo().forEach(s -> mapa.put(s.cups(), s));
        this.catalogo = Map.copyOf(mapa);
    }

    private static Archivo cargar() {
        try (InputStream in = ReglasSolicitud.class.getResourceAsStream(RECURSO)) {
            if (in == null) {
                throw new IllegalStateException("No se encontró " + RECURSO + " en el classpath");
            }
            return new ObjectMapper()
                    .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                    .readValue(in, Archivo.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public Optional<ServicioSalud> servicio(String cups) {
        return Optional.ofNullable(cups).map(catalogo::get);
    }

    public Pattern patronDiagnostico() { return patronDiagnostico; }
    public long valorMinimo() { return valorMinimo; }
    public long valorMaximo() { return valorMaximo; }
    public int observacionesMaximo() { return observacionesMaximo; }
    public int diasMaximosFechaProgramada() { return diasMaximosFechaProgramada; }

    record Archivo(String codigoDiagnosticoPatron, long valorEstimadoMinimo, long valorEstimadoMaximo,
                   int observacionesMaximo, int diasMaximosFechaProgramada, List<ServicioSalud> catalogo) {
    }
}

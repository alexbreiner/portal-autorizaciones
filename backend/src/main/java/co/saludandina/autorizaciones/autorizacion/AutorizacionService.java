package co.saludandina.autorizaciones.autorizacion;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import co.saludandina.autorizaciones.afiliado.Afiliado;
import co.saludandina.autorizaciones.afiliado.AfiliadoRepository;
import co.saludandina.autorizaciones.catalogo.ReglasSolicitud;
import co.saludandina.autorizaciones.catalogo.ServicioSalud;
import co.saludandina.autorizaciones.comun.ConflictoIdempotenciaException;
import co.saludandina.autorizaciones.comun.ErrorCampo;
import co.saludandina.autorizaciones.comun.NoEncontradoException;
import co.saludandina.autorizaciones.comun.RelojConfig;
import co.saludandina.autorizaciones.comun.ValidacionException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AutorizacionService {

    public static final int LIMITE_POR_DEFECTO = 20;
    public static final int LIMITE_MAXIMO = 50;

    private static final Logger log = LoggerFactory.getLogger(AutorizacionService.class);

    private final AfiliadoRepository afiliados;
    private final AutorizacionRepository autorizaciones;
    private final ValidadorSolicitud validador;
    private final ReglasSolicitud reglas;
    private final Clock reloj;

    public AutorizacionService(AfiliadoRepository afiliados, AutorizacionRepository autorizaciones,
                               ValidadorSolicitud validador, ReglasSolicitud reglas, Clock reloj) {
        this.afiliados = afiliados;
        this.autorizaciones = autorizaciones;
        this.validador = validador;
        this.reglas = reglas;
        this.reloj = reloj;
    }

    public record Resultado(RespuestaRadicacion respuesta, boolean reproducida) {
    }

    /**
     * Radica una solicitud de forma idempotente: la misma clave con los mismos datos devuelve la
     * autorización ya creada (reintento por caída de red o doble clic) sin crear otra.
     * Sin @Transactional a propósito: si dos reintentos llegan a la vez, el índice único rechaza el segundo
     * insert y aquí se responde con la autorización ganadora.
     */
    public Resultado radicar(SolicitudAutorizacion s, String claveIdempotencia) {
        LocalDate hoy = LocalDate.now(reloj);
        List<ErrorCampo> errores = validador.validar(s, claveIdempotencia, hoy);
        if (!errores.isEmpty()) {
            throw new ValidacionException(errores);
        }
        Afiliado afiliado = afiliados.findById(s.afiliadoId())
                .orElseThrow(() -> new NoEncontradoException("No existe un afiliado con ese identificador."));

        String huella = huella(s);
        Optional<Autorizacion> previa = autorizaciones.findByAfiliadoIdAndClaveIdempotencia(afiliado.getId(), claveIdempotencia);
        if (previa.isPresent()) {
            return reproducir(previa.get(), huella);
        }

        ServicioSalud servicio = reglas.servicio(s.cups()).orElseThrow();
        Decision decision = ReglasElegibilidad.evaluar(afiliado.getEstado(), afiliado.getFechaIngreso(),
                servicio.tipo(), s.fechaProgramada(), s.valorEstimado());

        Autorizacion nueva = new Autorizacion(afiliado.getId(), Instant.now(reloj).truncatedTo(ChronoUnit.MICROS),
                s.cups(), s.codigoDiagnostico(), s.fechaProgramada(), s.valorEstimado(), s.observaciones(), decision,
                claveIdempotencia, huella);
        try {
            nueva = autorizaciones.saveAndFlush(nueva);
        } catch (DataIntegrityViolationException carrera) {
            Autorizacion ganadora = autorizaciones.findByAfiliadoIdAndClaveIdempotencia(afiliado.getId(), claveIdempotencia)
                    .orElseThrow(() -> carrera);
            return reproducir(ganadora, huella);
        }
        // Solo identificadores y resultado: nunca diagnóstico, documento ni observaciones.
        log.info("Autorización radicada id={} afiliado={} cups={} estado={} auditoriaPosterior={}",
                nueva.codigoPublico(), nueva.getAfiliadoId(), nueva.getCups(), nueva.getEstado(), nueva.isAuditoriaPosterior());
        return new Resultado(RespuestaRadicacion.de(nueva), false);
    }

    @Transactional(readOnly = true)
    public HistorialAfiliado historial(String afiliadoId, String cursor, Integer limite) {
        int tamano = limite == null ? LIMITE_POR_DEFECTO : limite;
        if (tamano < 1 || tamano > LIMITE_MAXIMO) {
            throw new ValidacionException(List.of(new ErrorCampo("limite", "Debe estar entre 1 y " + LIMITE_MAXIMO + ".")));
        }
        Afiliado afiliado = afiliados.findById(afiliadoId)
                .orElseThrow(() -> new NoEncontradoException("No existe un afiliado con ese identificador."));

        // Se pide una fila de más para saber si hay otra página sin hacer un COUNT sobre miles de filas.
        PageRequest pagina = PageRequest.of(0, tamano + 1);
        List<FilaHistorial> filas = cursor == null || cursor.isBlank()
                ? autorizaciones.primeraPagina(afiliadoId, pagina)
                : paginaSiguiente(afiliadoId, Cursor.decodificar(cursor), pagina);

        boolean hayMas = filas.size() > tamano;
        List<FilaHistorial> visibles = hayMas ? filas.subList(0, tamano) : filas;
        String siguiente = null;
        if (hayMas) {
            FilaHistorial ultima = visibles.get(visibles.size() - 1);
            siguiente = new Cursor(ultima.fechaSolicitud(), ultima.id()).codificar();
        }

        List<HistorialAfiliado.Item> items = visibles.stream().map(this::item).toList();
        HistorialAfiliado.AfiliadoResumen resumen = new HistorialAfiliado.AfiliadoResumen(afiliado.getId(),
                afiliado.getNombre(), afiliado.getTipoDocumento(), afiliado.documentoEnmascarado(), afiliado.getPlan(),
                afiliado.getEstado());
        return new HistorialAfiliado(resumen, items, siguiente);
    }

    private List<FilaHistorial> paginaSiguiente(String afiliadoId, Cursor c, PageRequest pagina) {
        return autorizaciones.paginaDespuesDe(afiliadoId, c.fechaSolicitud(), c.id(), pagina);
    }

    private HistorialAfiliado.Item item(FilaHistorial f) {
        String descripcion = reglas.servicio(f.cups()).map(ServicioSalud::descripcion).orElse(f.cups());
        return new HistorialAfiliado.Item("AUT-" + f.id(), f.fechaSolicitud().atZone(RelojConfig.ZONA_NEGOCIO).toOffsetDateTime(),
                f.cups(), descripcion, f.estado(), f.motivo(), f.vigenteHasta());
    }

    private static Resultado reproducir(Autorizacion previa, String huella) {
        if (!huella.equals(previa.getHuellaSolicitud())) {
            throw new ConflictoIdempotenciaException();
        }
        return new Resultado(RespuestaRadicacion.de(previa), true);
    }

    /** Huella SHA-256 de los datos de la solicitud, para detectar una clave reutilizada con otros datos. */
    static String huella(SolicitudAutorizacion s) {
        String canonico = String.join("\u001F", s.afiliadoId(), s.cups(), s.codigoDiagnostico(),
                String.valueOf(s.fechaProgramada()), String.valueOf(s.valorEstimado()),
                s.observaciones() == null ? "" : s.observaciones());
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonico.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

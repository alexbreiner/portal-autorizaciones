package co.saludandina.autorizaciones.autorizacion;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import co.saludandina.autorizaciones.catalogo.ReglasSolicitud;
import co.saludandina.autorizaciones.comun.ErrorCampo;

import org.springframework.stereotype.Component;

/**
 * Validación de entrada de POST /autorizaciones con las reglas de contrato/reglas-solicitud.json.
 * Devuelve todos los errores a la vez (no se detiene en el primero) para que la pantalla marque cada campo.
 * Los mensajes son los mismos que muestra el cliente.
 */
@Component
public class ValidadorSolicitud {

    static final Pattern PATRON_CLAVE_IDEMPOTENCIA = Pattern.compile("^[A-Za-z0-9-]{8,64}$");
    private static final DateTimeFormatter FECHA_LEGIBLE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ReglasSolicitud reglas;

    public ValidadorSolicitud(ReglasSolicitud reglas) {
        this.reglas = reglas;
    }

    public List<ErrorCampo> validar(SolicitudAutorizacion s, String claveIdempotencia, LocalDate hoy) {
        List<ErrorCampo> errores = new ArrayList<>();

        if (claveIdempotencia == null || !PATRON_CLAVE_IDEMPOTENCIA.matcher(claveIdempotencia).matches()) {
            errores.add(new ErrorCampo("Idempotency-Key",
                    "La cabecera es obligatoria: de 8 a 64 caracteres (letras, números o guiones)."));
        }

        if (vacio(s.afiliadoId())) {
            errores.add(new ErrorCampo("afiliado_id", "El identificador del afiliado es obligatorio."));
        }

        if (vacio(s.cups())) {
            errores.add(new ErrorCampo("cups", "El servicio es obligatorio."));
        } else if (reglas.servicio(s.cups()).isEmpty()) {
            errores.add(new ErrorCampo("cups", "El servicio no está en el catálogo."));
        }

        if (vacio(s.codigoDiagnostico())) {
            errores.add(new ErrorCampo("codigo_diagnostico", "El diagnóstico es obligatorio."));
        } else if (!reglas.patronDiagnostico().matcher(s.codigoDiagnostico()).matches()) {
            errores.add(new ErrorCampo("codigo_diagnostico",
                    "Debe tener formato CIE-10: una letra mayúscula y dos dígitos, opcionalmente punto y uno o dos dígitos (ej. K80.2)."));
        }

        LocalDate maxima = hoy.plusDays(reglas.diasMaximosFechaProgramada());
        if (s.fechaProgramada() == null) {
            errores.add(new ErrorCampo("fecha_programada", "La fecha programada es obligatoria."));
        } else if (s.fechaProgramada().isBefore(hoy)) {
            errores.add(new ErrorCampo("fecha_programada", "La fecha programada no puede ser anterior a hoy."));
        } else if (s.fechaProgramada().isAfter(maxima)) {
            errores.add(new ErrorCampo("fecha_programada", "La fecha programada no puede ser posterior al "
                    + maxima.format(FECHA_LEGIBLE) + " (" + reglas.diasMaximosFechaProgramada() + " días)."));
        }

        if (s.valorEstimado() == null) {
            errores.add(new ErrorCampo("valor_estimado", "El valor estimado es obligatorio."));
        } else if (s.valorEstimado() < reglas.valorMinimo()) {
            errores.add(new ErrorCampo("valor_estimado", "El valor estimado debe ser mayor que 0."));
        } else if (s.valorEstimado() > reglas.valorMaximo()) {
            errores.add(new ErrorCampo("valor_estimado",
                    "El valor estimado no puede superar $" + pesos(reglas.valorMaximo()) + "."));
        }

        if (s.observaciones() != null && s.observaciones().length() > reglas.observacionesMaximo()) {
            errores.add(new ErrorCampo("observaciones",
                    "Las observaciones admiten máximo " + reglas.observacionesMaximo() + " caracteres."));
        }
        return errores;
    }

    private static boolean vacio(String v) {
        return v == null || v.isBlank();
    }

    private static String pesos(long valor) {
        return NumberFormat.getIntegerInstance(Locale.forLanguageTag("es-CO")).format(valor);
    }
}

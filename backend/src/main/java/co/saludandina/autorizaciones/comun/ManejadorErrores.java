package co.saludandina.autorizaciones.comun;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Traduce errores a la forma del contrato. Nunca devuelve ni registra los valores recibidos:
 * pueden contener diagnóstico o documento.
 */
@RestControllerAdvice
public class ManejadorErrores {

    private static final Logger log = LoggerFactory.getLogger(ManejadorErrores.class);

    @ExceptionHandler(ValidacionException.class)
    ResponseEntity<Map<String, List<ErrorCampo>>> validacion(ValidacionException ex) {
        return ResponseEntity.badRequest().body(Map.of("errores", ex.getErrores()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, List<ErrorCampo>>> cuerpoIlegible(HttpMessageNotReadableException ex) {
        if (ex.getCause() instanceof MismatchedInputException mie && !mie.getPath().isEmpty()) {
            String campo = mie.getPath().stream()
                    .map(JsonMappingException.Reference::getFieldName)
                    .filter(n -> n != null)
                    .reduce((a, b) -> b)
                    .orElse("cuerpo");
            return ResponseEntity.badRequest()
                    .body(Map.of("errores", List.of(new ErrorCampo(campo, mensajeFormato(campo)))));
        }
        return ResponseEntity.badRequest()
                .body(Map.of("errores", List.of(new ErrorCampo("cuerpo", "El cuerpo de la solicitud no es un JSON válido."))));
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    ResponseEntity<Map<String, List<ErrorCampo>>> cabeceraFaltante(MissingRequestHeaderException ex) {
        return ResponseEntity.badRequest()
                .body(Map.of("errores", List.of(new ErrorCampo(ex.getHeaderName(), "La cabecera es obligatoria."))));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<Map<String, List<ErrorCampo>>> parametroInvalido(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.badRequest()
                .body(Map.of("errores", List.of(new ErrorCampo(ex.getName(), "Valor inválido."))));
    }

    @ExceptionHandler(NoEncontradoException.class)
    ResponseEntity<Map<String, String>> noEncontrado(NoEncontradoException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("mensaje", ex.getMessage()));
    }

    @ExceptionHandler(ConflictoIdempotenciaException.class)
    ResponseEntity<Map<String, String>> conflicto(ConflictoIdempotenciaException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("mensaje", ex.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Map<String, String>> inesperado(Exception ex) {
        // Solo el tipo de excepción: el mensaje podría incluir datos de la petición.
        log.error("Error inesperado tipo={}", ex.getClass().getName());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("mensaje", "Ocurrió un error inesperado. Intente de nuevo."));
    }

    private static String mensajeFormato(String campo) {
        return switch (campo) {
            case "fecha_programada" -> "La fecha programada debe tener formato AAAA-MM-DD.";
            case "valor_estimado" -> "El valor estimado debe ser un número entero en pesos, sin decimales.";
            default -> "El valor no tiene el formato esperado.";
        };
    }
}

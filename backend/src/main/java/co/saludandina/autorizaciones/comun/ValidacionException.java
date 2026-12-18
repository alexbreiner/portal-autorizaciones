package co.saludandina.autorizaciones.comun;

import java.util.List;

public class ValidacionException extends RuntimeException {

    private final transient List<ErrorCampo> errores;

    public ValidacionException(List<ErrorCampo> errores) {
        super("Solicitud inválida: " + errores.size() + " error(es)");
        this.errores = List.copyOf(errores);
    }

    public List<ErrorCampo> getErrores() {
        return errores;
    }
}

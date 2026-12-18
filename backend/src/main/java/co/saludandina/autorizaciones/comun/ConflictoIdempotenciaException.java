package co.saludandina.autorizaciones.comun;

public class ConflictoIdempotenciaException extends RuntimeException {

    public ConflictoIdempotenciaException() {
        super("La clave de idempotencia ya se usó con datos distintos.");
    }
}

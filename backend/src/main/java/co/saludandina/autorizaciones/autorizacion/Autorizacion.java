package co.saludandina.autorizaciones.autorizacion;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

@Entity
@Table(name = "autorizacion")
public class Autorizacion {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "autorizacion_seq")
    @SequenceGenerator(name = "autorizacion_seq", sequenceName = "autorizacion_seq", allocationSize = 1)
    private Long id;

    /** FK simple (sin @ManyToOne): la autorización nunca necesita cargar el afiliado completo. */
    @Column(name = "afiliado_id", nullable = false)
    private String afiliadoId;

    @Column(name = "fecha_solicitud", nullable = false)
    private Instant fechaSolicitud;

    @Column(nullable = false)
    private String cups;

    /** Dato clínico sensible: se guarda, pero no se expone en el GET ni se registra en logs. */
    @Column(name = "codigo_diagnostico", nullable = false)
    private String codigoDiagnostico;

    @Column(name = "fecha_programada", nullable = false)
    private LocalDate fechaProgramada;

    @Column(name = "valor_estimado", nullable = false)
    private long valorEstimado;

    private String observaciones;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoAutorizacion estado;

    private String motivo;

    @Column(name = "vigente_hasta")
    private LocalDate vigenteHasta;

    @Column(name = "auditoria_posterior", nullable = false)
    private boolean auditoriaPosterior;

    @Column(name = "clave_idempotencia")
    private String claveIdempotencia;

    @Column(name = "huella_solicitud")
    private String huellaSolicitud;

    protected Autorizacion() {
    }

    public Autorizacion(String afiliadoId, Instant fechaSolicitud, String cups, String codigoDiagnostico,
                        LocalDate fechaProgramada, long valorEstimado, String observaciones, Decision decision,
                        String claveIdempotencia, String huellaSolicitud) {
        this.afiliadoId = afiliadoId;
        this.fechaSolicitud = fechaSolicitud;
        this.cups = cups;
        this.codigoDiagnostico = codigoDiagnostico;
        this.fechaProgramada = fechaProgramada;
        this.valorEstimado = valorEstimado;
        this.observaciones = observaciones;
        this.estado = decision.estado();
        this.motivo = decision.motivo();
        this.vigenteHasta = decision.vigenteHasta();
        this.auditoriaPosterior = decision.auditoriaPosterior();
        this.claveIdempotencia = claveIdempotencia;
        this.huellaSolicitud = huellaSolicitud;
    }

    public String codigoPublico() {
        return "AUT-" + id;
    }

    public Long getId() { return id; }
    public String getAfiliadoId() { return afiliadoId; }
    public String getCups() { return cups; }
    public EstadoAutorizacion getEstado() { return estado; }
    public String getMotivo() { return motivo; }
    public LocalDate getVigenteHasta() { return vigenteHasta; }
    public boolean isAuditoriaPosterior() { return auditoriaPosterior; }
    public String getHuellaSolicitud() { return huellaSolicitud; }

    @Override
    public String toString() {
        return "Autorizacion[id=" + id + ", afiliado=" + afiliadoId + ", cups=" + cups + ", estado=" + estado + "]";
    }
}

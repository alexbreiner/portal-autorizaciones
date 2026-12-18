package co.saludandina.autorizaciones.afiliado;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "afiliado")
public class Afiliado {

    @Id
    private String id;

    @Column(name = "tipo_documento", nullable = false)
    private String tipoDocumento;

    @Column(name = "numero_documento", nullable = false)
    private String numeroDocumento;

    @Column(nullable = false)
    private String nombre;

    @Column(nullable = false)
    private String plan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoAfiliado estado;

    @Column(name = "fecha_ingreso", nullable = false)
    private LocalDate fechaIngreso;

    protected Afiliado() {
    }

    public Afiliado(String id, String tipoDocumento, String numeroDocumento, String nombre, String plan,
                    EstadoAfiliado estado, LocalDate fechaIngreso) {
        this.id = id;
        this.tipoDocumento = tipoDocumento;
        this.numeroDocumento = numeroDocumento;
        this.nombre = nombre;
        this.plan = plan;
        this.estado = estado;
        this.fechaIngreso = fechaIngreso;
    }

    /** Solo los cuatro últimos dígitos. El número completo nunca sale de la API. */
    public String documentoEnmascarado() {
        String n = numeroDocumento == null ? "" : numeroDocumento;
        String ultimos = n.length() <= 4 ? n : n.substring(n.length() - 4);
        return "****" + ultimos;
    }

    public String getId() { return id; }
    public String getTipoDocumento() { return tipoDocumento; }
    public String getNombre() { return nombre; }
    public String getPlan() { return plan; }
    public EstadoAfiliado getEstado() { return estado; }
    public LocalDate getFechaIngreso() { return fechaIngreso; }

    @Override
    public String toString() {
        // Sin número de documento, por si alguien registra la entidad.
        return "Afiliado[id=" + id + ", estado=" + estado + "]";
    }
}

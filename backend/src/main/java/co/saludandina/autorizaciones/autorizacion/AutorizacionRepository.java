package co.saludandina.autorizaciones.autorizacion;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AutorizacionRepository extends JpaRepository<Autorizacion, Long> {

    Optional<Autorizacion> findByAfiliadoIdAndClaveIdempotencia(String afiliadoId, String claveIdempotencia);

    /** Primera página. Usa el índice (afiliado_id, fecha_solicitud DESC, id DESC). */
    @Query("""
            select new co.saludandina.autorizaciones.autorizacion.FilaHistorial(
                a.id, a.fechaSolicitud, a.cups, a.estado, a.motivo, a.vigenteHasta)
            from Autorizacion a
            where a.afiliadoId = :afiliadoId
            order by a.fechaSolicitud desc, a.id desc
            """)
    List<FilaHistorial> primeraPagina(@Param("afiliadoId") String afiliadoId, Pageable pagina);

    /** Páginas siguientes por cursor (keyset): costo constante sin importar qué tan profundo se navegue. */
    @Query("""
            select new co.saludandina.autorizaciones.autorizacion.FilaHistorial(
                a.id, a.fechaSolicitud, a.cups, a.estado, a.motivo, a.vigenteHasta)
            from Autorizacion a
            where a.afiliadoId = :afiliadoId
              and (a.fechaSolicitud < :fecha or (a.fechaSolicitud = :fecha and a.id < :id))
            order by a.fechaSolicitud desc, a.id desc
            """)
    List<FilaHistorial> paginaDespuesDe(@Param("afiliadoId") String afiliadoId, @Param("fecha") Instant fecha,
                                        @Param("id") Long id, Pageable pagina);
}

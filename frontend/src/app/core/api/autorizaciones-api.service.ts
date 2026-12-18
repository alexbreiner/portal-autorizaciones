import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, timeout } from 'rxjs';

import { HistorialAfiliado, RespuestaRadicacion, SolicitudAutorizacion } from './modelos';

/** Espera máxima antes de tratar la petición como caída de conexión (el gateway corta a los 30 s). */
export const ESPERA_MAXIMA_MS = 15_000;

/** Capa de acceso a datos: la única que conoce las URL y cabeceras del contrato. */
@Injectable({ providedIn: 'root' })
export class AutorizacionesApi {
  private readonly http = inject(HttpClient);

  historial(afiliadoId: string, cursor: string | null = null, limite = 20): Observable<HistorialAfiliado> {
    let params = new HttpParams().set('limite', limite);
    if (cursor) {
      params = params.set('cursor', cursor);
    }
    return this.http
      .get<HistorialAfiliado>(`/afiliados/${encodeURIComponent(afiliadoId)}/autorizaciones`, { params })
      .pipe(timeout(ESPERA_MAXIMA_MS));
  }

  /** La misma clave en cada reintento de la misma solicitud: el servidor no crea duplicados. */
  radicar(solicitud: SolicitudAutorizacion, claveIdempotencia: string): Observable<RespuestaRadicacion> {
    const headers = new HttpHeaders({ 'Idempotency-Key': claveIdempotencia });
    return this.http
      .post<RespuestaRadicacion>('/autorizaciones', solicitud, { headers })
      .pipe(timeout(ESPERA_MAXIMA_MS));
  }
}

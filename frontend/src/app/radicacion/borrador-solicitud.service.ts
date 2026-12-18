import { Injectable } from '@angular/core';

/**
 * Conserva la solicitud en curso sin violar la política de datos de los equipos compartidos.
 *
 * - En memoria (el propio formulario) vive todo lo digitado: sobrevive a caídas de conexión y reintentos.
 * - En sessionStorage solo se guarda lo NO sensible, para sobrevivir a una recarga de la página:
 *   afiliado, servicio, fecha, valor y la clave de idempotencia.
 * - NUNCA se guardan el diagnóstico (dato clínico) ni las observaciones (texto libre que suele contener
 *   datos clínicos). Tras una recarga la auxiliar debe volver a digitarlos.
 * - sessionStorage (no localStorage) muere al cerrar la pestaña: menos exposición en equipos compartidos.
 */
export const LLAVE_ALMACENAMIENTO = 'radicacion.borrador.v1';

export interface CamposSeguros {
  cups: string;
  fecha_programada: string;
  valor_estimado: number | null;
}

interface Guardado extends CamposSeguros {
  afiliado_id: string;
  clave: string;
}

@Injectable({ providedIn: 'root' })
export class BorradorSolicitudService {
  private guardado: Guardado | null = this.leer();
  private clave: string = this.guardado?.clave ?? nuevaClave();

  /** Afiliado de una solicitud que quedó a medias antes de recargar la página. */
  afiliadoPendiente(): string | null {
    return this.guardado?.afiliado_id ?? null;
  }

  /** Campos no sensibles recuperados para este afiliado, o null si no hay nada que recuperar. */
  recuperar(afiliadoId: string): CamposSeguros | null {
    const g = this.guardado;
    if (!g || g.afiliado_id !== afiliadoId) {
      return null;
    }
    const { cups, fecha_programada, valor_estimado } = g;
    return cups || fecha_programada || valor_estimado !== null ? { cups, fecha_programada, valor_estimado } : null;
  }

  /** Recibe solo los campos seguros: el tipo impide pasar el diagnóstico por error. */
  guardar(afiliadoId: string, campos: CamposSeguros): void {
    this.guardado = {
      afiliado_id: afiliadoId,
      cups: campos.cups ?? '',
      fecha_programada: campos.fecha_programada ?? '',
      valor_estimado: campos.valor_estimado ?? null,
      clave: this.clave,
    };
    try {
      sessionStorage.setItem(LLAVE_ALMACENAMIENTO, JSON.stringify(this.guardado));
    } catch {
      // Almacenamiento lleno o bloqueado: se conserva solo en memoria.
    }
  }

  /** Clave de la solicitud en curso. Se reutiliza en cada reintento hasta que haya una respuesta definitiva. */
  claveIdempotencia(): string {
    return this.clave;
  }

  /** La solicitud terminó (radicada, o se cambió de paciente): se borra el borrador y se prepara otra clave. */
  finalizar(): void {
    this.guardado = null;
    this.clave = nuevaClave();
    try {
      sessionStorage.removeItem(LLAVE_ALMACENAMIENTO);
    } catch {
      // nada que limpiar
    }
  }

  private leer(): Guardado | null {
    try {
      const crudo = sessionStorage.getItem(LLAVE_ALMACENAMIENTO);
      return crudo ? (JSON.parse(crudo) as Guardado) : null;
    } catch {
      return null;
    }
  }
}

function nuevaClave(): string {
  return crypto.randomUUID();
}

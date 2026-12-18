/** Tipos del contrato de la API (ver README.md). Los nombres siguen el JSON en snake_case. */
export type EstadoAutorizacion = 'APROBADA' | 'RECHAZADA' | 'PENDIENTE_AUDITORIA';
export type EstadoAfiliado = 'ACTIVO' | 'EN_MORA' | 'RETIRADO';
export type TipoServicio = 'PROGRAMADO' | 'URGENCIA';

export interface SolicitudAutorizacion {
  afiliado_id: string;
  cups: string;
  codigo_diagnostico: string;
  fecha_programada: string;
  valor_estimado: number;
  observaciones: string | null;
}

export interface RespuestaRadicacion {
  id: string;
  estado: EstadoAutorizacion;
  motivo: string | null;
  vigente_hasta: string | null;
}

export interface AfiliadoResumen {
  id: string;
  nombre: string;
  tipo_documento: string;
  documento_enmascarado: string;
  plan: string;
  estado: EstadoAfiliado;
}

export interface ItemAutorizacion {
  id: string;
  fecha_solicitud: string;
  cups: string;
  descripcion_servicio: string;
  estado: EstadoAutorizacion;
  motivo: string | null;
  vigente_hasta: string | null;
}

export interface HistorialAfiliado {
  afiliado: AfiliadoResumen;
  autorizaciones: ItemAutorizacion[];
  siguiente_cursor: string | null;
}

export interface ErrorCampo {
  campo: string;
  mensaje: string;
}

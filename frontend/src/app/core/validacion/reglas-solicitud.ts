import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

import reglasJson from '../../../../../contrato/reglas-solicitud.json';
import { TipoServicio } from '../api/modelos';

/**
 * Reglas de entrada leídas de contrato/reglas-solicitud.json, el mismo archivo que usa el servidor
 * (ValidadorSolicitud.java). Los mensajes son idénticos a los del servidor.
 * La validación del cliente es para la experiencia de uso; la que manda es la del servidor.
 */
export interface ServicioCatalogo {
  cups: string;
  descripcion: string;
  tipo: TipoServicio;
}

export const REGLAS = reglasJson as {
  codigoDiagnosticoPatron: string;
  valorEstimadoMinimo: number;
  valorEstimadoMaximo: number;
  observacionesMaximo: number;
  diasMaximosFechaProgramada: number;
  zonaHoraria: string;
  catalogo: ServicioCatalogo[];
};

export const CATALOGO: readonly ServicioCatalogo[] = REGLAS.catalogo;
const PATRON_DIAGNOSTICO = new RegExp(REGLAS.codigoDiagnosticoPatron);

/** Fecha de hoy (AAAA-MM-DD) en America/Bogota, sin importar la zona horaria del equipo. */
export function hoyEnBogota(ahora: Date = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: REGLAS.zonaHoraria,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(ahora);
}

export function sumarDias(fechaIso: string, dias: number): string {
  const [a, m, d] = fechaIso.split('-').map(Number);
  return new Date(Date.UTC(a, m - 1, d + dias)).toISOString().slice(0, 10);
}

/** AAAA-MM-DD -> dd/MM/aaaa, sin pasar por Date para no correr el día por zona horaria. */
export function fechaLegible(fechaIso: string | null): string {
  if (!fechaIso) {
    return '';
  }
  const [a, m, d] = fechaIso.slice(0, 10).split('-');
  return `${d}/${m}/${a}`;
}

const pesos = (v: number) => new Intl.NumberFormat('es-CO').format(v);
const vacio = (v: unknown) => v === null || v === undefined || (typeof v === 'string' && v.trim() === '');
const error = (mensaje: string): ValidationErrors => ({ mensaje });

export const validarCups: ValidatorFn = (c: AbstractControl) => {
  if (vacio(c.value)) return error('El servicio es obligatorio.');
  return CATALOGO.some((s) => s.cups === c.value) ? null : error('El servicio no está en el catálogo.');
};

export const validarDiagnostico: ValidatorFn = (c: AbstractControl) => {
  if (vacio(c.value)) return error('El diagnóstico es obligatorio.');
  return PATRON_DIAGNOSTICO.test(c.value)
    ? null
    : error(
        'Debe tener formato CIE-10: una letra mayúscula y dos dígitos, opcionalmente punto y uno o dos dígitos (ej. K80.2).',
      );
};

export function validarFechaProgramada(hoy: () => string = hoyEnBogota): ValidatorFn {
  return (c: AbstractControl) => {
    if (vacio(c.value)) return error('La fecha programada es obligatoria.');
    const valor = String(c.value);
    if (!/^\d{4}-\d{2}-\d{2}$/.test(valor)) return error('La fecha programada debe tener formato AAAA-MM-DD.');
    const minima = hoy();
    const maxima = sumarDias(minima, REGLAS.diasMaximosFechaProgramada);
    if (valor < minima) return error('La fecha programada no puede ser anterior a hoy.');
    if (valor > maxima) {
      return error(
        `La fecha programada no puede ser posterior al ${fechaLegible(maxima)} (${REGLAS.diasMaximosFechaProgramada} días).`,
      );
    }
    return null;
  };
}

export const validarValor: ValidatorFn = (c: AbstractControl) => {
  if (vacio(c.value)) return error('El valor estimado es obligatorio.');
  const v = Number(c.value);
  if (!Number.isInteger(v)) return error('El valor estimado debe ser un número entero en pesos, sin decimales.');
  if (v < REGLAS.valorEstimadoMinimo) return error('El valor estimado debe ser mayor que 0.');
  if (v > REGLAS.valorEstimadoMaximo) return error(`El valor estimado no puede superar $${pesos(REGLAS.valorEstimadoMaximo)}.`);
  return null;
};

export const validarObservaciones: ValidatorFn = (c: AbstractControl) => {
  const v = c.value as string | null;
  return v && v.length > REGLAS.observacionesMaximo
    ? error(`Las observaciones admiten máximo ${REGLAS.observacionesMaximo} caracteres.`)
    : null;
};

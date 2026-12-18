import { FormControl } from '@angular/forms';

import {
  hoyEnBogota,
  sumarDias,
  validarCups,
  validarDiagnostico,
  validarFechaProgramada,
  validarObservaciones,
  validarValor,
} from './reglas-solicitud';

const mensaje = (validador: (c: FormControl) => unknown, valor: unknown) =>
  (validador(new FormControl(valor)) as { mensaje?: string } | null)?.mensaje ?? null;

describe('reglas de la solicitud (mismas que el servidor)', () => {
  it('calcula "hoy" en America/Bogota aunque el equipo esté en otra zona', () => {
    // 02:00 UTC del 19/11 = 21:00 del 18/11 en Bogotá
    expect(hoyEnBogota(new Date('2026-11-19T02:00:00Z'))).toBe('2026-11-18');
  });

  it('acepta códigos CIE-10 válidos y rechaza los mal formados', () => {
    for (const ok of ['K80', 'K80.2', 'N18.69']) {
      expect(mensaje(validarDiagnostico, ok)).withContext(ok).toBeNull();
    }
    for (const malo of ['k80.2', 'K8', 'K80.', 'K80.123', '80.2', 'K80,2']) {
      expect(mensaje(validarDiagnostico, malo)).withContext(malo).toContain('CIE-10');
    }
    expect(mensaje(validarDiagnostico, '')).toBe('El diagnóstico es obligatorio.');
  });

  it('exige un CUPS del catálogo', () => {
    expect(mensaje(validarCups, '890701')).toBeNull();
    expect(mensaje(validarCups, '999999')).toBe('El servicio no está en el catálogo.');
  });

  it('acepta fechas desde hoy hasta 180 días después', () => {
    const hoy = () => '2026-11-18';
    const v = validarFechaProgramada(hoy);
    expect(mensaje(v, '2026-11-18')).toBeNull();
    expect(mensaje(v, sumarDias('2026-11-18', 180))).toBeNull();
    expect(mensaje(v, '2026-11-17')).toBe('La fecha programada no puede ser anterior a hoy.');
    expect(mensaje(v, sumarDias('2026-11-18', 181))).toBe(
      'La fecha programada no puede ser posterior al 17/05/2027 (180 días).',
    );
  });

  it('exige valor entero entre 1 y 500.000.000', () => {
    expect(mensaje(validarValor, 500_000_000)).toBeNull();
    expect(mensaje(validarValor, 0)).toBe('El valor estimado debe ser mayor que 0.');
    expect(mensaje(validarValor, 500_000_001)).toBe('El valor estimado no puede superar $500.000.000.');
    expect(mensaje(validarValor, 1500.5)).toContain('entero');
  });

  it('limita las observaciones a 500 caracteres', () => {
    expect(mensaje(validarObservaciones, 'a'.repeat(500))).toBeNull();
    expect(mensaje(validarObservaciones, 'a'.repeat(501))).toContain('500');
  });
});

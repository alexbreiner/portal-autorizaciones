import { TestBed } from '@angular/core/testing';

import { BorradorSolicitudService, LLAVE_ALMACENAMIENTO } from './borrador-solicitud.service';

describe('BorradorSolicitudService', () => {
  beforeEach(() => sessionStorage.clear());
  afterEach(() => sessionStorage.clear());

  it('persiste solo campos no sensibles y la clave de idempotencia', () => {
    const s = TestBed.inject(BorradorSolicitudService);
    s.guardar('AF-10233', { cups: '881602', fecha_programada: '2026-11-25', valor_estimado: 240000 });

    const guardado = JSON.parse(sessionStorage.getItem(LLAVE_ALMACENAMIENTO)!);
    expect(Object.keys(guardado).sort()).toEqual(['afiliado_id', 'clave', 'cups', 'fecha_programada', 'valor_estimado']);
    expect(guardado.clave).toBe(s.claveIdempotencia());
  });

  it('tras una recarga recupera los campos y la misma clave (reintento sin duplicar)', () => {
    const antes = TestBed.inject(BorradorSolicitudService);
    antes.guardar('AF-10233', { cups: '881602', fecha_programada: '2026-11-25', valor_estimado: 240000 });
    const clave = antes.claveIdempotencia();

    const despues = new BorradorSolicitudService(); // simula la página recargada
    expect(despues.afiliadoPendiente()).toBe('AF-10233');
    expect(despues.recuperar('AF-10233')).toEqual({ cups: '881602', fecha_programada: '2026-11-25', valor_estimado: 240000 });
    expect(despues.recuperar('AF-99999')).toBeNull();
    expect(despues.claveIdempotencia()).toBe(clave);
  });

  it('al finalizar borra el almacenamiento y genera otra clave', () => {
    const s = TestBed.inject(BorradorSolicitudService);
    s.guardar('AF-10233', { cups: '881602', fecha_programada: '', valor_estimado: null });
    const clave = s.claveIdempotencia();
    s.finalizar();
    expect(sessionStorage.getItem(LLAVE_ALMACENAMIENTO)).toBeNull();
    expect(s.claveIdempotencia()).not.toBe(clave);
  });
});

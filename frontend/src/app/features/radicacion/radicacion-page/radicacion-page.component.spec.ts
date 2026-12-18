import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import axe from 'axe-core';

import { HistorialAfiliado } from '../../../core/api/modelos';
import { RadicacionPageComponent } from './radicacion-page.component';
import { hoyEnBogota, sumarDias } from '../../../core/validacion/reglas-solicitud';

const HISTORIAL: HistorialAfiliado = {
  afiliado: {
    id: 'AF-88412',
    nombre: 'Héctor Lasso Rueda',
    tipo_documento: 'CC',
    documento_enmascarado: '****9002',
    plan: 'Oro',
    estado: 'ACTIVO',
  },
  autorizaciones: Array.from({ length: 20 }, (_, i) => ({
    id: `AUT-${776209 - i}`,
    fecha_solicitud: '2026-11-17T08:00:00-05:00',
    cups: '399501',
    descripcion_servicio: 'Hemodiálisis',
    estado: i === 3 ? ('RECHAZADA' as const) : ('APROBADA' as const),
    motivo: i === 3 ? 'La cobertura está suspendida porque la cuota del plan no está al día.' : null,
    vigente_hasta: i === 3 ? null : '2026-12-19',
  })),
  siguiente_cursor: 'cursor-pagina-2',
};

describe('RadicacionPageComponent', () => {
  let fixture: ComponentFixture<RadicacionPageComponent>;
  let http: HttpTestingController;
  let el: HTMLElement;
  const fecha = sumarDias(hoyEnBogota(), 7);

  beforeEach(async () => {
    sessionStorage.clear();
    await TestBed.configureTestingModule({
      imports: [RadicacionPageComponent],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    fixture = TestBed.createComponent(RadicacionPageComponent);
    http = TestBed.inject(HttpTestingController);
    el = fixture.nativeElement;
    document.body.appendChild(el); // para foco y axe
    fixture.detectChanges();
  });

  afterEach(() => {
    http.verify();
    el.remove();
    sessionStorage.clear();
  });

  function escribir(selector: string, valor: string, evento = 'input'): void {
    const campo = el.querySelector<HTMLInputElement | HTMLSelectElement>(selector)!;
    campo.value = valor;
    campo.dispatchEvent(new Event(evento));
    fixture.detectChanges();
  }

  function buscarAfiliado(): void {
    escribir('#afiliado', 'af-88412');
    el.querySelector<HTMLFormElement>('form[role=search]')!.dispatchEvent(new Event('submit'));
    http.expectOne((r) => r.url === '/afiliados/AF-88412/autorizaciones').flush(HISTORIAL);
    fixture.detectChanges();
  }

  function llenarSolicitud(): void {
    escribir('#cups', '399501', 'change');
    escribir('#codigo_diagnostico', 'n18.6');
    escribir('#fecha_programada', fecha);
    escribir('#valor_estimado', '350000');
    escribir('#observaciones', 'Sesión de los lunes');
  }

  function radicar(): void {
    const form = el.querySelector<HTMLFormElement>('app-solicitud-form form')!;
    form.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
  }

  it('muestra el afiliado con el documento enmascarado y una sola página del historial', () => {
    buscarAfiliado();
    expect(el.textContent).toContain('Héctor Lasso Rueda');
    expect(el.textContent).toContain('CC terminado en 9002');
    expect(el.textContent).not.toContain('16789002');
    expect(el.querySelectorAll('tbody tr').length).toBe(20);
    expect(el.textContent).toContain('La cobertura está suspendida');
  });

  it('"Ver más" pide la página siguiente con el cursor y la agrega', () => {
    buscarAfiliado();
    el.querySelector<HTMLButtonElement>('.boton-secundario')!.click();
    const req = http.expectOne((r) => r.url === '/afiliados/AF-88412/autorizaciones');
    expect(req.request.params.get('cursor')).toBe('cursor-pagina-2');
    req.flush({ ...HISTORIAL, autorizaciones: HISTORIAL.autorizaciones.slice(0, 5).map((a) => ({ ...a, id: a.id + '-b' })), siguiente_cursor: null });
    fixture.detectChanges();
    expect(el.querySelectorAll('tbody tr').length).toBe(25);
    expect(el.querySelector('.boton-secundario')).toBeNull();
  });

  it('valida en el cliente con los mensajes del servidor y enfoca el primer error', () => {
    buscarAfiliado();
    radicar();
    http.expectNone('/autorizaciones');
    expect(document.activeElement?.id).toBe('cups');
    expect(el.querySelector('#cups')!.getAttribute('aria-invalid')).toBe('true');
    expect(el.querySelector('#cups')!.getAttribute('aria-describedby')).toContain('cups-error');
    expect(el.textContent).toContain('El servicio es obligatorio.');
  });

  it('envía con clave de idempotencia e ignora el doble clic mientras se envía', () => {
    buscarAfiliado();
    llenarSolicitud();
    radicar();
    radicar(); // clic repetido del incidente

    const req = http.expectOne('/autorizaciones');
    expect(req.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/);
    expect(req.request.body).toEqual({
      afiliado_id: 'AF-88412',
      cups: '399501',
      codigo_diagnostico: 'N18.6',
      fecha_programada: fecha,
      valor_estimado: 350000,
      observaciones: 'Sesión de los lunes',
    });
    expect(el.querySelector<HTMLButtonElement>('app-solicitud-form button[type=submit]')!.disabled).toBeTrue();

    req.flush({ id: 'AUT-776300', estado: 'APROBADA', motivo: null, vigente_hasta: sumarDias(fecha, 30) });
    http.expectOne((r) => r.url === '/afiliados/AF-88412/autorizaciones').flush(HISTORIAL);
    fixture.detectChanges();
    expect(el.textContent).toContain('Solicitud AUT-776300: Aprobada');
    expect(el.querySelector<HTMLSelectElement>('#cups')!.value).toBe('');
  });

  it('si se cae la conexión conserva lo digitado y reintenta con la MISMA clave', () => {
    buscarAfiliado();
    llenarSolicitud();
    radicar();
    const primero = http.expectOne('/autorizaciones');
    const clave = primero.request.headers.get('Idempotency-Key');
    primero.error(new ProgressEvent('error'), { status: 0 });
    fixture.detectChanges();

    expect(el.textContent).toContain('No se pudo confirmar el envío');
    expect(el.querySelector<HTMLInputElement>('#codigo_diagnostico')!.value).toBe('N18.6');

    radicar();
    const reintento = http.expectOne('/autorizaciones');
    expect(reintento.request.headers.get('Idempotency-Key')).toBe(clave);
    reintento.flush({ id: 'AUT-776300', estado: 'APROBADA', motivo: null, vigente_hasta: null });
    http.expectOne((r) => r.url === '/afiliados/AF-88412/autorizaciones').flush(HISTORIAL);
  });

  it('muestra el rechazo de negocio con su motivo', () => {
    buscarAfiliado();
    llenarSolicitud();
    radicar();
    http.expectOne('/autorizaciones').flush(
      { id: 'AUT-776301', estado: 'RECHAZADA', motivo: 'Este servicio requiere 90 días de antigüedad.', vigente_hasta: null },
      { status: 201, statusText: 'Created' },
    );
    http.expectOne((r) => r.url === '/afiliados/AF-88412/autorizaciones').flush(HISTORIAL);
    fixture.detectChanges();
    expect(el.textContent).toContain('Rechazada');
    expect(el.textContent).toContain('Este servicio requiere 90 días de antigüedad.');
  });

  it('pinta los errores 400 del servidor en su campo', () => {
    buscarAfiliado();
    llenarSolicitud();
    radicar();
    http.expectOne('/autorizaciones').flush(
      { errores: [{ campo: 'fecha_programada', mensaje: 'La fecha programada no puede ser anterior a hoy.' }] },
      { status: 400, statusText: 'Bad Request' },
    );
    fixture.detectChanges();
    fixture.detectChanges(); // el efecto que aplica los errores marca la vista para el siguiente ciclo
    expect(el.querySelector('#fecha_programada-error')!.textContent).toContain('no puede ser anterior a hoy');
    expect(el.querySelector('#fecha_programada')!.getAttribute('aria-invalid')).toBe('true');
  });

  it('nunca guarda el diagnóstico ni las observaciones en el almacenamiento del navegador', () => {
    buscarAfiliado();
    llenarSolicitud();
    const todo = JSON.stringify({ ...sessionStorage }) + JSON.stringify({ ...localStorage });
    expect(todo).toContain('399501');
    expect(todo).not.toContain('N18.6');
    expect(todo).not.toContain('Sesión de los lunes');
  });

  it('no tiene violaciones de accesibilidad WCAG 2.x A/AA (axe), incluso con errores visibles', async () => {
    buscarAfiliado();
    radicar(); // muestra errores de validación
    await fixture.whenStable();
    const resultado = await axe.run(el, { runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21aa', 'wcag22aa'] } });
    const resumen = resultado.violations.map((v) => `${v.id}: ${v.nodes.map((n) => n.target.join(' ')).join(', ')}`);
    expect(resumen).toEqual([]);
  });
});

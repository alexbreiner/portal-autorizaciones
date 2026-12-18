import {
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  Component,
  DestroyRef,
  ElementRef,
  HostListener,
  OnInit,
  effect,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';

import { BorradorSolicitudService } from '../../services/borrador-solicitud.service';
import { ErrorCampo, SolicitudAutorizacion } from '../../../../core/api/modelos';
import {
  CATALOGO,
  REGLAS,
  hoyEnBogota,
  sumarDias,
  validarCups,
  validarDiagnostico,
  validarFechaProgramada,
  validarObservaciones,
  validarValor,
} from '../../../../core/validacion/reglas-solicitud';

type Campo = 'cups' | 'codigo_diagnostico' | 'fecha_programada' | 'valor_estimado' | 'observaciones';
const ORDEN_CAMPOS: Campo[] = ['cups', 'codigo_diagnostico', 'fecha_programada', 'valor_estimado', 'observaciones'];

/** Formulario de la solicitud: valida igual que el servidor, conserva lo digitado y muestra errores accesibles. */
@Component({
  selector: 'app-solicitud-form',
  standalone: true,
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './solicitud-form.component.html',
})
export class SolicitudFormComponent implements OnInit {
  readonly afiliadoId = input.required<string>();
  readonly enviando = input(false);
  readonly erroresServidor = input<ErrorCampo[]>([]);
  readonly enviar = output<SolicitudAutorizacion>();

  private readonly borrador = inject(BorradorSolicitudService);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly cdr = inject(ChangeDetectorRef);

  protected readonly catalogo = CATALOGO;
  protected readonly maxObservaciones = REGLAS.observacionesMaximo;
  protected readonly hoy = hoyEnBogota();
  protected readonly fechaMaxima = sumarDias(this.hoy, REGLAS.diasMaximosFechaProgramada);
  protected readonly recuperado = signal(false);
  protected readonly intentoEnviar = signal(false);

  readonly form = new FormGroup({
    cups: new FormControl('', { nonNullable: true, validators: validarCups }),
    codigo_diagnostico: new FormControl('', { nonNullable: true, validators: validarDiagnostico }),
    fecha_programada: new FormControl('', { nonNullable: true, validators: validarFechaProgramada() }),
    valor_estimado: new FormControl<number | null>(null, validarValor),
    observaciones: new FormControl('', { nonNullable: true, validators: validarObservaciones }),
  });

  constructor() {
    // Errores 400 del servidor: se pintan en su campo y se enfoca el primero.
    effect(() => {
      const errores = this.erroresServidor();
      for (const e of errores) {
        this.form.get(e.campo)?.setErrors({ mensaje: e.mensaje });
        this.form.get(e.campo)?.markAsTouched();
      }
      if (errores.length) {
        this.intentoEnviar.set(true);
        this.cdr.markForCheck();
        queueMicrotask(() => this.enfocarPrimerError());
      }
    }, { allowSignalWrites: true });
  }

  ngOnInit(): void {
    const recuperados = this.borrador.recuperar(this.afiliadoId());
    if (recuperados) {
      this.form.patchValue(recuperados);
      this.form.markAsDirty();
      this.recuperado.set(true);
    }
    this.form.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      const v = this.form.getRawValue();
      this.borrador.guardar(this.afiliadoId(), {
        cups: v.cups,
        fecha_programada: v.fecha_programada,
        valor_estimado: v.valor_estimado,
      });
    });
  }

  /** Advierte antes de cerrar o recargar con una solicitud sin radicar (diagnóstico y observaciones se perderían). */
  @HostListener('window:beforeunload', ['$event'])
  advertirSalida(evento: BeforeUnloadEvent): void {
    if (this.form.dirty) {
      evento.preventDefault();
      evento.returnValue = '';
    }
  }

  protected error(campo: Campo): string | null {
    const c = this.form.controls[campo];
    return c.touched || this.intentoEnviar() ? (c.errors?.['mensaje'] ?? null) : null;
  }

  protected describir(campo: Campo, ayuda?: string): string | null {
    const ids = [ayuda, this.error(campo) ? `${campo}-error` : null].filter(Boolean);
    return ids.length ? ids.join(' ') : null;
  }

  protected camposConError(): number {
    return ORDEN_CAMPOS.filter((c) => this.form.controls[c].invalid).length;
  }

  protected diagnosticoEnMayusculas(): void {
    const c = this.form.controls.codigo_diagnostico;
    const mayus = c.value.toUpperCase();
    if (mayus !== c.value) {
      c.setValue(mayus);
    }
  }

  protected enviarSolicitud(): void {
    if (this.enviando()) {
      return; // segundo clic mientras se envía: se ignora
    }
    this.intentoEnviar.set(true);
    this.form.markAllAsTouched();
    if (this.form.invalid) {
      this.enfocarPrimerError();
      return;
    }
    const v = this.form.getRawValue();
    this.enviar.emit({
      afiliado_id: this.afiliadoId(),
      cups: v.cups,
      codigo_diagnostico: v.codigo_diagnostico.trim(),
      fecha_programada: v.fecha_programada,
      valor_estimado: Number(v.valor_estimado),
      observaciones: v.observaciones.trim() || null,
    });
  }

  /** Tras una radicación exitosa: formulario limpio para el siguiente paciente de la fila. */
  reiniciar(): void {
    this.form.reset();
    this.intentoEnviar.set(false);
    this.recuperado.set(false);
  }

  private enfocarPrimerError(): void {
    const primero = ORDEN_CAMPOS.find((c) => this.form.controls[c].invalid);
    if (primero) {
      this.host.nativeElement.querySelector<HTMLElement>(`#${primero}`)?.focus();
    }
  }
}

import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, ElementRef, OnInit, inject, signal, viewChild } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Subscription, finalize } from 'rxjs';

import { AfiliadoFichaComponent } from '../components/afiliado-ficha/afiliado-ficha.component';
import { AutorizacionesApi } from '../../../core/api/autorizaciones-api.service';
import { AutorizacionesListaComponent } from '../components/autorizaciones-lista/autorizaciones-lista.component';
import { BorradorSolicitudService } from '../services/borrador-solicitud.service';
import { ErrorCampo, HistorialAfiliado, RespuestaRadicacion, SolicitudAutorizacion } from '../../../core/api/modelos';
import { fechaLegible } from '../../../core/validacion/reglas-solicitud';
import { SolicitudFormComponent } from '../components/solicitud-form/solicitud-form.component';

/**
 * Contenedor de la pantalla de radicación: dueño del estado (búsqueda, historial, envío) y de la
 * comunicación con la API. Los componentes hijos solo presentan y emiten eventos.
 */
@Component({
  selector: 'app-radicacion-page',
  standalone: true,
  imports: [ReactiveFormsModule, AfiliadoFichaComponent, AutorizacionesListaComponent, SolicitudFormComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './radicacion-page.component.html',
})
export class RadicacionPageComponent implements OnInit {
  private readonly api = inject(AutorizacionesApi);
  private readonly borrador = inject(BorradorSolicitudService);
  private readonly formulario = viewChild(SolicitudFormComponent);
  private readonly resultadoRef = viewChild<ElementRef<HTMLElement>>('resultadoRegion');

  readonly busqueda = new FormControl('', { nonNullable: true, validators: Validators.required });
  readonly formBusqueda = new FormGroup({ afiliado: this.busqueda });
  readonly historial = signal<HistorialAfiliado | null>(null);
  readonly buscando = signal(false);
  readonly errorBusqueda = signal<string | null>(null);
  readonly cargandoMas = signal(false);
  readonly errorLista = signal<string | null>(null);
  readonly enviando = signal(false);
  readonly resultado = signal<RespuestaRadicacion | null>(null);
  readonly errorEnvio = signal<string | null>(null);
  readonly erroresServidor = signal<ErrorCampo[]>([]);

  protected readonly fechaLegible = fechaLegible;
  protected readonly etiquetaEstado = { APROBADA: 'Aprobada', RECHAZADA: 'Rechazada', PENDIENTE_AUDITORIA: 'Pendiente de auditoría médica' };
  private busquedaEnCurso?: Subscription;

  ngOnInit(): void {
    // Tras una recarga, se vuelve a abrir el afiliado de la solicitud que quedó a medias.
    const pendiente = this.borrador.afiliadoPendiente();
    if (pendiente) {
      this.busqueda.setValue(pendiente);
      this.buscar();
    }
  }

  buscar(): void {
    const id = this.busqueda.value.trim().toUpperCase();
    if (!id) {
      this.errorBusqueda.set('Digite el identificador del afiliado, por ejemplo AF-10233.');
      return;
    }
    const cambiaDePaciente = this.historial()?.afiliado.id !== id;
    if (cambiaDePaciente) {
      this.historial.set(null);
      this.resultado.set(null);
      this.errorEnvio.set(null);
    }
    this.errorBusqueda.set(null);
    this.buscando.set(true);
    this.busquedaEnCurso?.unsubscribe(); // si se busca otro afiliado, la respuesta vieja no debe pisar la nueva
    this.busquedaEnCurso = this.api
      .historial(id)
      .pipe(finalize(() => this.buscando.set(false)))
      .subscribe({
        next: (h) => {
          if (this.borrador.afiliadoPendiente() && this.borrador.afiliadoPendiente() !== h.afiliado.id) {
            this.borrador.finalizar(); // la solicitud a medias era de otro paciente
          }
          this.historial.set(h);
        },
        error: (e: HttpErrorResponse) =>
          this.errorBusqueda.set(
            e.status === 404
              ? `No existe un afiliado con el identificador ${id}.`
              : 'No se pudo consultar el afiliado por un problema de conexión. Intente de nuevo.',
          ),
      });
  }

  cargarMas(): void {
    const actual = this.historial();
    if (!actual?.siguiente_cursor || this.cargandoMas()) {
      return;
    }
    this.cargandoMas.set(true);
    this.errorLista.set(null);
    this.api
      .historial(actual.afiliado.id, actual.siguiente_cursor)
      .pipe(finalize(() => this.cargandoMas.set(false)))
      .subscribe({
        next: (pagina) =>
          this.historial.set({
            afiliado: pagina.afiliado,
            autorizaciones: [...actual.autorizaciones, ...pagina.autorizaciones],
            siguiente_cursor: pagina.siguiente_cursor,
          }),
        error: () => this.errorLista.set('No se pudieron cargar más autorizaciones. Intente de nuevo.'),
      });
  }

  radicar(solicitud: SolicitudAutorizacion): void {
    if (this.enviando()) {
      return;
    }
    this.enviando.set(true);
    this.errorEnvio.set(null);
    this.erroresServidor.set([]);
    this.resultado.set(null);
    this.api
      .radicar(solicitud, this.borrador.claveIdempotencia())
      .pipe(finalize(() => this.enviando.set(false)))
      .subscribe({
        next: (r) => {
          this.resultado.set(r);
          this.formulario()?.reiniciar();
          this.borrador.finalizar();
          this.refrescarHistorial(solicitud.afiliado_id);
          queueMicrotask(() => this.resultadoRef()?.nativeElement.focus());
        },
        error: (e: HttpErrorResponse) => this.manejarErrorEnvio(e),
      });
  }

  private manejarErrorEnvio(e: HttpErrorResponse): void {
    if (e.status === 400 && Array.isArray(e.error?.errores)) {
      this.erroresServidor.set(e.error.errores);
    } else if (e.status === 404) {
      this.errorEnvio.set('El afiliado ya no existe. Búsquelo de nuevo.');
    } else if (e.status === 409) {
      // La clave ya se usó con otros datos: probablemente la primera solicitud sí se radicó.
      this.borrador.finalizar();
      this.errorEnvio.set(
        'Esta solicitud ya se había radicado con datos diferentes. Revise el historial antes de radicar otra.',
      );
      this.refrescarHistorial(this.historial()?.afiliado.id);
    } else {
      // Caída de red, tiempo agotado o 5xx: no sabemos si llegó. Se conserva todo y se reintenta con la misma clave.
      this.errorEnvio.set(
        'No se pudo confirmar el envío por un problema de conexión. Sus datos siguen en el formulario: ' +
          'pulse "Radicar solicitud" para reintentar. No se creará una autorización duplicada.',
      );
    }
  }

  private refrescarHistorial(afiliadoId: string | undefined): void {
    if (!afiliadoId) {
      return;
    }
    this.api.historial(afiliadoId).subscribe({ next: (h) => this.historial.set(h), error: () => undefined });
  }
}

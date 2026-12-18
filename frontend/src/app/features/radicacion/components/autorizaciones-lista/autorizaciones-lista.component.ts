import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';

import { ItemAutorizacion } from '../../../../core/api/modelos';
import { fechaLegible } from '../../../../core/validacion/reglas-solicitud';

/**
 * Presentación: historial paginado. Nunca se pide ni se pinta el historial completo
 * (miles de filas congelaban el navegador en el portal actual): 20 por página y "Ver más" con cursor.
 */
@Component({
  selector: 'app-autorizaciones-lista',
  standalone: true,
  imports: [DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="tarjeta" aria-labelledby="historial-titulo">
      <h2 id="historial-titulo">Autorizaciones del afiliado</h2>
      @if (autorizaciones().length === 0) {
        <p>El afiliado no tiene autorizaciones registradas.</p>
      } @else {
        <div class="tabla-contenedor" role="region" aria-labelledby="historial-titulo" tabindex="0">
          <table>
            <caption class="solo-lectores">De la más reciente a la más antigua</caption>
            <thead>
              <tr>
                <th scope="col">Número</th>
                <th scope="col">Solicitada</th>
                <th scope="col">Servicio</th>
                <th scope="col">Estado</th>
                <th scope="col">Vigente hasta</th>
              </tr>
            </thead>
            <tbody>
              @for (a of autorizaciones(); track a.id) {
                <tr>
                  <td>{{ a.id }}</td>
                  <td>{{ a.fecha_solicitud | date: 'dd/MM/yyyy HH:mm' : '-0500' }}</td>
                  <td>{{ a.cups }} · {{ a.descripcion_servicio }}</td>
                  <td>
                    <span [class]="'insignia insignia-' + a.estado">{{ etiqueta[a.estado] }}</span>
                    @if (a.motivo) {
                      <span class="motivo">{{ a.motivo }}</span>
                    }
                  </td>
                  <td>{{ fechaLegible(a.vigente_hasta) || '—' }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        <p class="pie-lista">
          Mostrando {{ autorizaciones().length }} autorizaciones{{ hayMas() ? '' : ' (no hay más)' }}.
        </p>
        @if (hayMas()) {
          <button type="button" class="boton-secundario" (click)="cargarMas.emit()" [disabled]="cargando()">
            {{ cargando() ? 'Cargando…' : 'Ver más autorizaciones' }}
          </button>
        }
      }
    </section>
  `,
})
export class AutorizacionesListaComponent {
  readonly autorizaciones = input.required<ItemAutorizacion[]>();
  readonly hayMas = input(false);
  readonly cargando = input(false);
  readonly cargarMas = output<void>();

  protected readonly fechaLegible = fechaLegible;
  protected readonly etiqueta = { APROBADA: 'Aprobada', RECHAZADA: 'Rechazada', PENDIENTE_AUDITORIA: 'Pendiente de auditoría' };
}

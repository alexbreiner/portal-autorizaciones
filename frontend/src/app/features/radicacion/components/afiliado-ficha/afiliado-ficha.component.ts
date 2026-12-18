import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

import { AfiliadoResumen } from '../../../../core/api/modelos';

/** Presentación: datos mínimos del afiliado. El documento llega ya enmascarado desde la API. */
@Component({
  selector: 'app-afiliado-ficha',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="tarjeta" aria-labelledby="ficha-titulo">
      <h2 id="ficha-titulo">{{ afiliado().nombre }}</h2>
      <dl class="ficha">
        <div><dt>Afiliado</dt><dd>{{ afiliado().id }}</dd></div>
        <div>
          <dt>Documento</dt>
          <dd>{{ afiliado().tipo_documento }} terminado en {{ ultimos() }}</dd>
        </div>
        <div><dt>Plan</dt><dd>{{ afiliado().plan }}</dd></div>
        <div>
          <dt>Estado</dt>
          <dd><span class="insignia" [class]="'insignia insignia-' + afiliado().estado">{{ etiqueta() }}</span></dd>
        </div>
      </dl>
      @if (advertencia(); as texto) {
        <p class="aviso aviso-advertencia">{{ texto }}</p>
      }
    </section>
  `,
})
export class AfiliadoFichaComponent {
  readonly afiliado = input.required<AfiliadoResumen>();

  readonly ultimos = computed(() => this.afiliado().documento_enmascarado.replace(/\D/g, ''));
  readonly etiqueta = computed(() => ETIQUETAS[this.afiliado().estado]);
  readonly advertencia = computed(() => {
    switch (this.afiliado().estado) {
      case 'EN_MORA':
        return 'Cobertura suspendida por mora: solo se autorizan servicios de urgencias.';
      case 'RETIRADO':
        return 'Afiliado retirado: no se pueden autorizar servicios.';
      default:
        return null;
    }
  });
}

const ETIQUETAS = { ACTIVO: 'Activo', EN_MORA: 'En mora', RETIRADO: 'Retirado' } as const;

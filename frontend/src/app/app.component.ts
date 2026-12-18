import { Component } from '@angular/core';
import { RadicacionPageComponent } from './features/radicacion/radicacion-page/radicacion-page.component';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RadicacionPageComponent],
  template: '<app-radicacion-page />',
})
export class AppComponent {}

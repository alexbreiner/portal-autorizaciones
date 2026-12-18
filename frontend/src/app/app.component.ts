import { Component } from '@angular/core';
import { RadicacionPageComponent } from './radicacion/radicacion-page.component';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RadicacionPageComponent],
  template: '<app-radicacion-page />',
})
export class AppComponent {}

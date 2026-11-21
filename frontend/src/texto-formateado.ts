import { Component, computed, input, inject } from '@angular/core';
import { DomSanitizer } from '@angular/platform-browser';
import { htmlDelTexto } from './texto-enriquecido';

@Component({
  selector: 'app-texto-formateado',
  template: '<div class="texto-formateado" [innerHTML]="html()"></div>'
})
export class TextoFormateado {
  private readonly sanitizer = inject(DomSanitizer);
  readonly texto = input('');
  readonly html = computed(() => this.sanitizer.bypassSecurityTrustHtml(htmlDelTexto(this.texto())));
}


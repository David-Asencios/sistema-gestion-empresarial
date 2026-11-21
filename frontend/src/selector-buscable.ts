import { Component, computed, input, output, signal } from '@angular/core';
import { MatAutocompleteModule } from '@angular/material/autocomplete';

export type OpcionSelector = {
  id: number;
  etiqueta: string;
  busqueda?: string;
  deshabilitada?: boolean;
};

type Crear = { crear: string };

function normalizar(texto: string) {
  return texto.trim().toLocaleLowerCase('es').normalize('NFD').replace(/\p{M}/gu, '');
}

@Component({
  selector: 'app-selector-buscable',
  imports: [MatAutocompleteModule],
  template: `
    <label>
      {{ etiqueta() }}
      <input type="text" autocomplete="off" [attr.name]="nombre()" [attr.aria-required]="obligatorio() || null"
        [value]="texto()" [placeholder]="placeholder()" [disabled]="deshabilitado()"
        [matAutocomplete]="sugerencias" (input)="escribir($any($event.target).value)"
        (focus)="$any($event.target).select()">
    </label>
    <mat-autocomplete #sugerencias="matAutocomplete" [displayWith]="mostrar"
      (optionSelected)="elegir($event.option.value)" (closed)="restaurar()">
      @for (opcion of coincidencias(); track opcion.id) {
        <mat-option [value]="opcion" [disabled]="opcion.deshabilitada ?? false">{{ opcion.etiqueta }}</mat-option>
      } @empty {
        <mat-option disabled>{{ opciones().length ? 'Sin coincidencias' : 'No hay registros disponibles' }}</mat-option>
      }
      @if (creacion(); as nueva) {
        <mat-option [value]="nueva">{{ etiquetaCrear() }} «{{ nueva.crear }}»</mat-option>
      }
    </mat-autocomplete>
  `
})
export class SelectorBuscable {
  readonly etiqueta = input.required<string>();
  readonly nombre = input.required<string>();
  readonly opciones = input.required<OpcionSelector[]>();
  readonly seleccionado = input<number | null>(null);
  readonly placeholder = input('');
  readonly deshabilitado = input(false);
  readonly obligatorio = input(false);
  readonly etiquetaCrear = input('');
  readonly elegirId = output<number>();
  readonly crear = output<string>();
  readonly edicion = output<boolean>();

  private readonly borrador = signal<string | null>(null);
  readonly texto = computed(() => this.borrador() ??
    (this.opciones().find(opcion => opcion.id === this.seleccionado())?.etiqueta ?? ''));
  readonly coincidencias = computed(() => {
    const palabras = normalizar(this.borrador() ?? '').split(/\s+/).filter(Boolean);
    return this.opciones().filter(opcion => {
      const datos = normalizar(opcion.busqueda ?? opcion.etiqueta);
      return palabras.every(palabra => datos.includes(palabra));
    }).slice(0, 30);
  });
  readonly creacion = computed<Crear | null>(() => {
    const nombre = this.borrador()?.trim() ?? '';
    if (!this.etiquetaCrear() || !nombre || nombre.length > 150) return null;
    const yaExiste = this.opciones().some(opcion => normalizar(opcion.busqueda ?? opcion.etiqueta) === normalizar(nombre));
    return yaExiste ? null : {crear: nombre};
  });

  readonly mostrar = (valor: OpcionSelector | Crear | null) =>
    valor && 'etiqueta' in valor ? valor.etiqueta : this.texto();

  escribir(texto: string) {
    this.borrador.set(texto);
    this.edicion.emit(true);
  }

  elegir(valor: OpcionSelector | Crear) {
    this.restaurar();
    if ('id' in valor) this.elegirId.emit(valor.id);
    else this.crear.emit(valor.crear);
  }

  restaurar() {
    if (this.borrador() !== null) {
      this.borrador.set(null);
      this.edicion.emit(false);
    }
  }
}


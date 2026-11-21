import { AfterViewInit, ChangeDetectorRef, Component, ElementRef, forwardRef, inject, input, OnDestroy, viewChild } from '@angular/core';
import { AbstractControl, ControlValueAccessor, NG_VALIDATORS, NG_VALUE_ACCESSOR, ValidationErrors, Validator } from '@angular/forms';
import Quill from 'quill';
import { COLORES_TEXTO, colorPermitido, envolverFormato, htmlDelTexto, textoPlano } from './texto-enriquecido';

@Component({
  selector: 'app-editor-texto',
  providers: [
    {provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => EditorTexto), multi: true},
    {provide: NG_VALIDATORS, useExisting: forwardRef(() => EditorTexto), multi: true}
  ],
  template: `
    <div class="editor-formato">
      <div #barra class="barra-formato" role="toolbar" aria-label="Formato del texto">
        <button type="button" class="ql-bold" title="Negrita" aria-label="Negrita"></button>
        <button type="button" class="ql-italic" title="Cursiva" aria-label="Cursiva"></button>
        <button type="button" class="ql-underline" title="Subrayado" aria-label="Subrayado"></button>
        <button type="button" class="ql-list" value="bullet" title="Viñetas" aria-label="Viñetas"></button>
        <button type="button" class="ql-list" value="ordered" title="Lista numerada" aria-label="Lista numerada"></button>
        <select class="ql-color" title="Color del texto" aria-label="Color del texto">
          @for (color of colores; track color) { <option [value]="color">{{ nombresColor[color] }}</option> }
        </select>
        <button type="button" class="ql-clean" title="Quitar formato" aria-label="Quitar formato"></button>
      </div>
      <div #contenido></div>
    </div>
  `
})
export class EditorTexto implements AfterViewInit, OnDestroy, ControlValueAccessor, Validator {
  readonly etiqueta = input('Alcances y consideraciones');
  readonly limite = input(50000);
  readonly colores = COLORES_TEXTO;
  readonly nombresColor: Record<string, string> = {
    '#000000': 'Negro', '#0057a8': 'Azul', '#b42318': 'Rojo',
    '#16665b': 'Verde', '#9a6700': 'Ocre', '#595959': 'Gris'
  };
  private readonly contenido = viewChild.required<ElementRef<HTMLElement>>('contenido');
  private readonly barra = viewChild.required<ElementRef<HTMLElement>>('barra');
  private readonly cdr = inject(ChangeDetectorRef);
  private editor: Quill | null = null;
  private valor = '';
  private deshabilitado = false;
  private cambiar: (valor: string) => void = () => {};
  private tocar: () => void = () => {};

  ngAfterViewInit() {
    const editor = new Quill(this.contenido().nativeElement, {
      theme: 'snow',
      formats: ['bold', 'italic', 'underline', 'color', 'list'],
      modules: {toolbar: this.barra().nativeElement, history: {userOnly: true}},
      readOnly: this.deshabilitado
    });
    editor.clipboard.addMatcher(Node.ELEMENT_NODE, (_nodo, delta) => {
      for (const operacion of delta.ops) {
        const color = operacion.attributes?.['color'];
        if (color && !colorPermitido(String(color))) delete operacion.attributes!['color'];
      }
      return delta;
    });
    this.editor = editor;
    editor.root.setAttribute('role', 'textbox');
    editor.root.setAttribute('aria-label', this.etiqueta());
    editor.root.setAttribute('aria-multiline', 'true');
    this.aplicarValor();
    this.actualizarBarra();
    editor.on('text-change', this.alCambiar);
    editor.on('selection-change', this.alSeleccionar);
  }

  private readonly alCambiar = (_delta: unknown, _anterior: unknown, origen: string) => {
    if (origen !== 'user' || !this.editor) return;
    const texto = this.editor.getText().slice(0, -1);
    this.valor = texto.trim() ? envolverFormato(this.editor.getSemanticHTML()) : '';
    this.cambiar(this.valor);
    this.cdr.markForCheck();
  };

  private readonly alSeleccionar = (rango: unknown) => {
    if (rango === null) this.tocar();
  };

  writeValue(valor: string | null) {
    const siguiente = valor ?? '';
    if (siguiente === this.valor) return;
    this.valor = siguiente;
    this.aplicarValor();
  }

  private aplicarValor() {
    const editor = this.editor;
    if (!editor) return;
    const rango = editor.getSelection();
    editor.setContents(editor.clipboard.convert({html: htmlDelTexto(this.valor)}), 'silent');
    editor.history.clear();
    if (rango) editor.setSelection(Math.min(rango.index, editor.getLength() - 1), 0, 'silent');
  }

  registerOnChange(fn: (valor: string) => void) { this.cambiar = fn; }
  registerOnTouched(fn: () => void) { this.tocar = fn; }
  setDisabledState(deshabilitado: boolean) {
    this.deshabilitado = deshabilitado;
    this.editor?.enable(!deshabilitado);
    this.actualizarBarra();
  }

  private actualizarBarra() {
    if (!this.editor) return;
    this.barra().nativeElement.querySelectorAll<HTMLButtonElement | HTMLSelectElement>('button,select')
      .forEach(control => control.disabled = this.deshabilitado);
  }

  validate(control: AbstractControl): ValidationErrors | null {
    const largo = textoPlano(String(control.value ?? '')).length;
    return largo > this.limite() ? {maxlength: {requiredLength: this.limite(), actualLength: largo}} : null;
  }

  ngOnDestroy() {
    this.editor?.off('text-change', this.alCambiar);
    this.editor?.off('selection-change', this.alSeleccionar);
  }
}


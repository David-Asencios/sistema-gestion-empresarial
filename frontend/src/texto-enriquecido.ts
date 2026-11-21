export const MARCA_FORMATO = '<div data-texto-enriquecido="true">';
export const COLORES_TEXTO = ['#000000', '#0057a8', '#b42318', '#16665b', '#9a6700', '#595959'];

export function colorPermitido(color: string): boolean {
  const muestra = document.createElement('span');
  muestra.style.color = color;
  const actual = muestra.style.color;
  return COLORES_TEXTO.some(hex => {
    muestra.style.color = hex;
    return muestra.style.color === actual;
  });
}

export function tieneFormato(texto: string): boolean {
  return texto.trimStart().startsWith(MARCA_FORMATO);
}

export function limpiarHtml(html: string): string {
  const plantilla = document.createElement('template');
  plantilla.innerHTML = html;
  plantilla.content.querySelectorAll('script,style,iframe,object,embed,svg,math,img,video,audio').forEach(nodo => nodo.remove());
  const etiquetas = new Set(['P', 'DIV', 'BR', 'STRONG', 'B', 'EM', 'I', 'U', 'SPAN', 'UL', 'OL', 'LI']);
  for (const elemento of Array.from(plantilla.content.querySelectorAll('*')).reverse()) {
    if (!etiquetas.has(elemento.tagName)) {
      elemento.replaceWith(...Array.from(elemento.childNodes));
      continue;
    }
    const color = (elemento as HTMLElement).style.color;
    Array.from(elemento.attributes).forEach(atributo => elemento.removeAttribute(atributo.name));
    if (color) {
      if (colorPermitido(color)) (elemento as HTMLElement).style.color = color;
    }
  }
  plantilla.content.querySelectorAll('p').forEach(parrafo => {
    if (!(parrafo.textContent ?? '').replace(/\u00a0/g, ' ').trim() && !parrafo.querySelector('br,ul,ol,li')) {
      parrafo.appendChild(document.createElement('br'));
    }
  });
  return plantilla.innerHTML;
}

export function htmlDelTexto(texto: string | null | undefined): string {
  if (!texto) return '';
  if (tieneFormato(texto)) {
    const contenedor = document.createElement('template');
    contenedor.innerHTML = texto.trim();
    return limpiarHtml(contenedor.content.firstElementChild?.innerHTML ?? '');
  }
  return texto.replace(/\r\n?/g, '\n').split('\n').map(linea => {
    const p = document.createElement('p');
    if (linea) p.textContent = linea;
    else p.appendChild(document.createElement('br'));
    return p.outerHTML;
  }).join('');
}

export function textoPlano(texto: string): string {
  const contenedor = document.createElement('div');
  contenedor.innerHTML = htmlDelTexto(texto);
  contenedor.querySelectorAll('p,div,li').forEach(nodo => nodo.appendChild(document.createTextNode('\n')));
  contenedor.querySelectorAll('br').forEach(nodo => nodo.replaceWith(document.createTextNode('\n')));
  return (contenedor.textContent ?? '').replace(/\u00a0/g, ' ').trim();
}

export function envolverFormato(html: string): string {
  return MARCA_FORMATO + limpiarHtml(html) + '</div>';
}

export function combinarTextos(actual: string, nuevo: string): string {
  if (!tieneFormato(actual) && !tieneFormato(nuevo)) return [actual.trimEnd(), nuevo].filter(Boolean).join('\n\n');
  return envolverFormato(htmlDelTexto(actual) + (actual ? '<p><br></p>' : '') + htmlDelTexto(nuevo));
}


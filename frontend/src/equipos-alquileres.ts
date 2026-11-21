import { DatePipe } from '@angular/common';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectorRef, Component, inject, input, OnInit, output, TemplateRef, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { firstValueFrom } from 'rxjs';
import { fechaHoraLima } from './fechas';

type Estado = 'PROGRAMADA' | 'ENTREGADA' | 'DEVUELTA' | 'CANCELADA';
type FichaEquipo = {codigo: string; nombre: string; serie: string | null;
  calibracionHasta: string | null; apto: boolean; motivoBloqueo: string | null};
type Equipo = FichaEquipo & {id: number; estado: 'DISPONIBLE' | 'ALQUILADO'; proximaEntrega: string | null; proximoCliente: string | null};
type Item = {id: number; descripcion: string; cantidad: number; dias: number; asignadas: number; codigo: string; cliente: string};
type Unidad = {id: number; detalleId: number; cotizacionId: number; cotizacion: string; cliente: string; contacto: string | null; descripcion: string;
  equipoId: number; equipo: string; serie: string | null; estado: Estado; equipoAlquilado: boolean; entregaPrevista: string; devolucionPrevista: string;
  entregaReal: string | null; devolucionReal: string | null; recibidoPor: string | null; devueltoApto: boolean | null;
  observacion: string | null};
type Plan = {detalleId: number; unidadId: number | null; descripcion: string; maximo: number; dias: number | null;
  entrega: string; devolucion: string; equipos: number[]};
type Movimiento = {unidad: Unidad; tipo: 'entrega' | 'devolucion'; recibidoPor: string; apto: boolean; observacion: string};
type Pagina = {contenido: Unidad[]; totalPaginas: number};

@Component({
  selector: 'app-equipos-alquileres',
  imports: [DatePipe, FormsModule, MatButtonModule, MatDialogModule, MatSnackBarModule],
  templateUrl: './equipos-alquileres.html'
})
export class EquiposAlquileres implements OnInit {
  readonly cotizacionId = input<number | null>(null);
  readonly admin = input(false);
  readonly abrirCotizacion = output<number>();
  private readonly http = inject(HttpClient);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly base = '/api/alquileres';
  private readonly dialogo = inject(MatDialog);
  private readonly aviso = inject(MatSnackBar);
  private readonly plantillaMovimiento = viewChild.required<TemplateRef<unknown>>('dialogoMovimiento');
  private dialogoMovimiento: MatDialogRef<unknown> | null = null;

  readonly estados: Record<Estado, string> = {
    PROGRAMADA: 'Entregas pendientes', ENTREGADA: 'Devoluciones pendientes', DEVUELTA: 'Devoluciones registradas', CANCELADA: 'Programaciones canceladas'
  };
  readonly estadosLista = Object.keys(this.estados) as Estado[];
  vista: 'equipos' | 'alquileres' = 'equipos';
  equipos: Equipo[] = [];
  unidades: Unidad[] = [];
  items: Item[] = [];
  candidatos: Equipo[] = [];
  filtroEquipos = '';
  buscandoEquipos = false;
  errorDisponibilidad = '';
  private consultaEquipos = 0;
  ficha: {id: number | null; datos: FichaEquipo; alquilado: boolean} | null = null;
  plan: Plan | null = null;
  movimiento: Movimiento | null = null;
  filtro: Estado | '' = '';
  pagina = 0;
  totalPaginas = 0;
  ocupado = false;
  error = '';
  mensaje = '';
  disponibilidadConsultada = false;
  private inicial = '';

  get candidatosFiltrados(): Equipo[] {
    const filtro = this.filtroEquipos.trim().toLocaleLowerCase('es');
    return this.candidatos.filter(e => [e.codigo, e.nombre, e.serie]
      .some(valor => valor?.toLocaleLowerCase('es').includes(filtro)));
  }

  get hayCambios(): boolean {
    const abierto = this.ficha ?? this.plan ?? this.movimiento;
    return abierto !== null && JSON.stringify(abierto) !== this.inicial;
  }

  ngOnInit() {
    if (this.cotizacionId() !== null) this.vista = 'alquileres';
    void this.ejecutar(() => this.cargar());
  }

  cambiarVista(vista: 'equipos' | 'alquileres') {
    if (vista === this.vista || !this.aceptarSalida()) return;
    return this.ejecutar(async () => {
      this.limpiarEditor();
      this.vista = vista;
      this.pagina = 0;
      await this.cargar();
    });
  }

  filtrar(filtro: Estado | '', pagina = 0) {
    if (!this.aceptarSalida()) return;
    return this.ejecutar(async () => {
      this.limpiarEditor();
      this.filtro = filtro;
      this.pagina = pagina;
      await this.cargar();
    });
  }

  editarEquipo(equipo?: Equipo) {
    if (!this.aceptarSalida()) return;
    this.limpiarEditor();
    this.error = '';
    this.mensaje = '';
    this.ficha = {id: equipo?.id ?? null, alquilado: equipo?.estado === 'ALQUILADO', datos: {
      codigo: equipo?.codigo ?? '', nombre: equipo?.nombre ?? '', serie: equipo?.serie ?? '',
      calibracionHasta: equipo?.calibracionHasta ?? '', apto: equipo?.apto ?? true,
      motivoBloqueo: equipo?.motivoBloqueo ?? ''
    }};
    this.inicial = JSON.stringify(this.ficha);
    this.enfocarEditor();
  }

  guardarEquipo() {
    const ficha = this.ficha;
    if (!ficha) return;
    return this.guardar(ficha.id === null ? 'POST' : 'PUT',
      ficha.id === null ? '/equipos' : '/equipos/' + ficha.id,
      {...ficha.datos, calibracionHasta: ficha.datos.calibracionHasta || null}, 'Equipo guardado.');
  }

  abrirPlanParaItem(item: Item) {
    this.abrirPlan(item.id, item.descripcion, item.cantidad - item.asignadas, item.dias);
  }

  editarPlan(unidad: Unidad) {
    this.abrirPlan(unidad.detalleId, unidad.descripcion, 1, null, unidad);
  }

  private abrirPlan(detalleId: number, descripcion: string, maximo: number, dias: number | null, unidad?: Unidad) {
    if (!this.aceptarSalida()) return;
    this.limpiarEditor();
    this.error = '';
    this.mensaje = '';
    const entrega = unidad?.entregaPrevista.slice(0, 16) ?? fechaHoraLima();
    this.plan = {detalleId, unidadId: unidad?.id ?? null, descripcion, maximo, dias,
      entrega,
      devolucion: unidad?.devolucionPrevista.slice(0, 16) ?? this.proponerDevolucion(entrega, dias), equipos: unidad ? [unidad.equipoId] : []};
    this.inicial = JSON.stringify(this.plan);
    this.enfocarEditor();
    void this.buscarDisponibles();
  }

  cambiarEntrega(entrega: string) {
    const p = this.plan;
    if (!p) return;
    const anterior = this.proponerDevolucion(p.entrega, p.dias);
    p.entrega = entrega;
    if (!p.devolucion || p.devolucion === anterior) p.devolucion = this.proponerDevolucion(entrega, p.dias);
    void this.buscarDisponibles();
  }

  cambiarDevolucion(devolucion: string) {
    if (!this.plan) return;
    this.plan.devolucion = devolucion;
    void this.buscarDisponibles();
  }

  private proponerDevolucion(entrega: string, dias: number | null): string {
    if (!entrega || dias === null) return '';
    // El formulario usa horas de Lima independientemente de la zona del navegador.
    const fecha = new Date(entrega + 'Z');
    if (!Number.isFinite(fecha.getTime())) return '';
    fecha.setUTCDate(fecha.getUTCDate() + dias);
    return Number.isFinite(fecha.getTime()) ? fecha.toISOString().slice(0, 16) : '';
  }

  async buscarDisponibles() {
    const p = this.plan;
    const consulta = ++this.consultaEquipos;
    this.candidatos = [];
    this.disponibilidadConsultada = false;
    this.errorDisponibilidad = '';
    this.buscandoEquipos = false;
    if (!p || !p.entrega || !p.devolucion || p.devolucion <= p.entrega) return;

    this.buscandoEquipos = true;
    const query = new URLSearchParams({detalleId: String(p.detalleId),
      entregaPrevista: p.entrega, devolucionPrevista: p.devolucion});
    if (p.unidadId !== null) query.set('excepto', String(p.unidadId));
    try {
      const candidatos = await this.get<Equipo[]>(this.base + '/disponibles?' + query);
      if (consulta !== this.consultaEquipos) return;
      this.candidatos = candidatos;
      this.disponibilidadConsultada = true;
      p.equipos = p.equipos.filter(id => candidatos.some(e => e.id === id));
    } catch {
      if (consulta === this.consultaEquipos) this.errorDisponibilidad = 'No se pudo consultar la disponibilidad.';
    } finally {
      if (consulta === this.consultaEquipos) {
        this.buscandoEquipos = false;
        this.cdr.markForCheck();
      }
    }
  }

  seleccionarEquipo(id: number, incluir: boolean) {
    const p = this.plan;
    if (!p) return;
    if (!incluir) p.equipos = p.equipos.filter(e => e !== id);
    else if (p.unidadId !== null) p.equipos = [id];
    else if (p.equipos.length < p.maximo) p.equipos = [...p.equipos, id];
  }

  guardarPlan() {
    const p = this.plan;
    if (!p || !this.disponibilidadConsultada || !p.equipos.length) return;
    const fechas = {entregaPrevista: p.entrega, devolucionPrevista: p.devolucion};
    return p.unidadId === null
      ? this.guardar('POST', '', {...fechas, detalleId: p.detalleId, equipos: p.equipos}, 'Alquiler programado.')
      : this.guardar('PUT', '/' + p.unidadId + '/programacion', {...fechas, equipoId: p.equipos[0]}, 'Programación actualizada.');
  }

  registrar(unidad: Unidad, tipo: Movimiento['tipo']) {
    if (!this.aceptarSalida()) return;
    this.limpiarEditor();
    this.error = '';
    this.mensaje = '';
    this.movimiento = {unidad, tipo, recibidoPor: tipo === 'entrega' ? (unidad.contacto ?? '') : '', apto: true, observacion: ''};
    this.inicial = JSON.stringify(this.movimiento);
    this.dialogoMovimiento = this.dialogo.open(this.plantillaMovimiento(), {
      width: '460px',
      maxWidth: 'calc(100vw - 32px)',
      ariaLabelledBy: 'titulo-movimiento-alquiler',
      autoFocus: '[name="recibidoPor"], [name="apto"]',
      disableClose: true
    });
    this.dialogoMovimiento.keydownEvents().subscribe(evento => {
      if (evento.key === 'Escape') this.cerrarEditor();
    });
  }

  guardarMovimiento() {
    const m = this.movimiento;
    if (!m) return;
    const entrega = m.tipo === 'entrega';
    return this.guardar('POST', '/' + m.unidad.id + '/' + m.tipo,
      entrega ? {recibidoPor: m.recibidoPor.trim()} : {apto: m.apto, observacion: m.observacion},
      entrega ? 'Entrega registrada.' : 'Devolución registrada.', true);
  }

  anular(unidad: Unidad) {
    if (this.aceptarSalida() && window.confirm('¿Cancelar el alquiler programado para ' + unidad.equipo + '?')) {
      return this.guardar('POST', '/' + unidad.id + '/cancelacion', null, 'Programación cancelada.');
    }
  }

  cerrarEditor() {
    if (this.aceptarSalida()) this.limpiarEditor();
  }

  private enfocarEditor() {
    requestAnimationFrame(() => {
      const encabezado = document.getElementById('editor-alquiler');
      encabezado?.scrollIntoView({block: 'center'});
      encabezado?.focus({preventScroll: true});
    });
  }

  private limpiarEditor() {
    this.ficha = null;
    this.plan = null;
    if (this.dialogoMovimiento) {
      this.dialogoMovimiento.close();
      this.dialogoMovimiento = null;
      this.error = '';
    }
    this.movimiento = null;
    this.filtroEquipos = '';
    void this.buscarDisponibles();
  }

  private aceptarSalida() {
    return !this.ocupado && (!this.hayCambios || window.confirm('¿Quieres descartar los cambios del formulario?'));
  }

  private async cargar() {
    if (this.vista === 'equipos') {
      this.equipos = await this.get<Equipo[]>(this.base + '/equipos');
      return;
    }
    const params = new URLSearchParams({pagina: String(this.pagina)});
    const cotizacion = this.cotizacionId();
    if (cotizacion !== null) params.set('cotizacionId', String(cotizacion));
    if (this.filtro) params.set('estado', this.filtro);
    const [pagina, items] = await Promise.all([
      this.get<Pagina>(this.base + '?' + params),
      cotizacion === null ? Promise.resolve([]) : this.get<Item[]>(this.base + '/cotizacion/' + cotizacion)
    ]);
    this.unidades = pagina.contenido;
    this.totalPaginas = pagina.totalPaginas;
    this.items = items;
  }

  private guardar(metodo: string, ruta: string, body: unknown, mensaje: string, confirmarEnPantalla = false) {
    return this.ejecutar(async () => {
      await this.get('/api/auth/csrf');
      await firstValueFrom(this.http.request(metodo, this.base + ruta, {body}));
      this.limpiarEditor();
      if (confirmarEnPantalla) this.aviso.open(mensaje, 'Cerrar', {duration: 5000});
      else this.mensaje = mensaje;
      await this.cargar();
    });
  }

  private get<T>(url: string) { return firstValueFrom(this.http.get<T>(url)); }

  private async ejecutar(tarea: () => Promise<void>) {
    if (this.ocupado) return;
    this.ocupado = true;
    this.error = '';
    this.mensaje = '';
    try { await tarea(); }
    catch (e) {
      if (e instanceof HttpErrorResponse && e.error && typeof e.error === 'object') {
        this.error = e.error.mensaje ?? Object.values(e.error).filter(v => typeof v === 'string').join(' · ');
      }
      this.error ||= 'No se pudo completar la operación.';
    } finally {
      this.ocupado = false;
      this.cdr.markForCheck();
    }
  }
}

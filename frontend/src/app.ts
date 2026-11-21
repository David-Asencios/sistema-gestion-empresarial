import { A11yModule } from '@angular/cdk/a11y';
import { CurrencyPipe, DatePipe, NgTemplateOutlet } from '@angular/common';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { afterNextRender, ChangeDetectorRef, Component, HostListener, inject, Injector, OnInit, TemplateRef, viewChild, signal } from '@angular/core';
import { AbstractControl, FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { firstValueFrom } from 'rxjs';
import { CAMPOS, Campo, ESTADOS, Modulo, TITULOS } from './campos';
import { Perfil, SesionLocal } from './sesion';
import { fechaActualLima } from './fechas';
import { EditorTexto } from './editor-texto';
import { TextoFormateado } from './texto-formateado';
import { combinarTextos, textoPlano } from './texto-enriquecido';
import { EquiposAlquileres } from './equipos-alquileres';
import { OpcionSelector, SelectorBuscable } from './selector-buscable';

type Fila = Record<string, any>;
type NuevoConcepto = {catalogo: 'servicios' | 'productos'; nombre: string; tipo: 'SERVICIO' | 'ALQUILER'; precioReferencial: number | null};
type OpcionCliente = {id?: number; nombre: string; predeterminada: boolean};
type ContactoCliente = OpcionCliente & {telefono?: string; telefonoAlternativo?: string; correo?: string};
type DireccionCliente = OpcionCliente & {direccion: string};
type OpcionesCliente = {contactos: ContactoCliente[]; direcciones: DireccionCliente[]};
type Vista = 'inicio' | 'equipos-alquileres' | Modulo;
type Pagina = { contenido: Fila[]; totalElementos: number; totalPaginas: number };
type Acceso = { usuario: Perfil; sesion: { expiraAbsolutamenteEn: string } };
type PlantillaAlcance = {id: number; nombre: string; texto: string; servicios: number[]; productos: number[]};
type Responsable = {id: number; nombre: string};
type Gestion = {id: number; tipo: 'APERTURA' | 'GESTION' | 'CIERRE'; momento: string; autor: string;
  nota: string | null; fecha: string | null; accion: string | null; responsableId: number | null; responsable: string | null};
type Pendiente = {cotizacionId: number; codigo: string; cliente: string; gestion: Gestion};
type Bandeja = {hoy: string; pendientes: Pendiente[]};
type FormularioSeguimiento = {modo: 'agregar' | 'gestionar' | 'cerrar'; fecha: string; accion: string;
  responsableId: number | null; nota: string};

@Component({
  selector: 'app-root',
  imports: [FormsModule, CurrencyPipe, DatePipe, MatButtonModule, NgTemplateOutlet, A11yModule, EquiposAlquileres, MatDialogModule, SelectorBuscable, EditorTexto, TextoFormateado],
  templateUrl: './app.html'
})
export class App implements OnInit {
  readonly sesion = inject(SesionLocal);
  conflictoEdicion: {url: string; tipo: 'clientes' | 'cotizaciones'} | null = null;
  datosActuales: {tipo: 'clientes' | 'cotizaciones'; registro: Fila} | null = null;
  private readonly plantillaDatosActuales = viewChild.required<TemplateRef<unknown>>('datosActualesDialogo');
  private dialogoDatosActuales: MatDialogRef<unknown> | null = null;

  get camposActuales(): Campo[] {
    return this.datosActuales?.tipo === 'clientes' ? CAMPOS.clientes : [
      {key:'asunto', label:'Asunto'}, {key:'fechaEmision', label:'Fecha de emisión'},
      {key:'vigenciaDias', label:'Vigencia (días)'}, {key:'alcanceServicio', label:'Alcances'},
      {key:'comentarioInterno', label:'Comentario interno'}
    ];
  }

  verDatosActuales() {
    const conflicto = this.conflictoEdicion;
    if (!conflicto) return;
    return this.ejecutar(async () => {
      const registro = await this.get<Fila>(conflicto.url);
      if (conflicto.tipo === 'clientes') registro['opciones'] = await this.cargarOpcionesCliente(registro['id']);
      this.datosActuales = {tipo: conflicto.tipo, registro};
      this.dialogoDatosActuales = this.dialogo.open(this.plantillaDatosActuales(), {
        width:'680px', maxWidth:'calc(100vw - 32px)', ariaLabelledBy:'titulo-datos-actuales'
      });
    });
  }
  private readonly http = inject(HttpClient);
  archivoPdf: File | null = null;
  private readonly injector = inject(Injector);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly dialogo = inject(MatDialog);
  private readonly plantillaNuevoConcepto = viewChild.required<TemplateRef<unknown>>('formularioNuevoConcepto');
  private dialogoNuevoConcepto: MatDialogRef<unknown> | null = null;
  nuevoConcepto: NuevoConcepto | null = null;
  private readonly plantillaNuevoCliente = viewChild.required<TemplateRef<unknown>>('formularioNuevoCliente');
  private dialogoNuevoCliente: MatDialogRef<unknown> | null = null;
  readonly camposNuevoCliente = CAMPOS.clientes.filter(campo => campo.key !== 'activo');
  nuevoCliente: Fila | null = null;
  readonly guardandoNuevoCliente = signal(false);
  private nuevoClienteInicial = '';
  readonly titulos = TITULOS;
  readonly estados = ESTADOS;
  readonly modulos: Modulo[] = ['cotizaciones', 'clientes', 'servicios', 'productos', 'plantillas-alcance', 'usuarios'];
  readonly iconos = {cotizaciones:'▤', clientes:'♙', servicios:'◇', productos:'▦', 'plantillas-alcance':'▧', usuarios:'⚙'};
  readonly catalogosPlantilla = ['servicios', 'productos'] as const;
  vista: Vista = 'inicio';
  readonly alquileresVista = viewChild(EquiposAlquileres);
  alquilerCotizacionId: number | null = null;
  iniciando = true;
  ocupado = false;
  error = '';
  erroresCampo: Record<string, string> = {};
  private formularioInicial = '';
  private detalleInicial = '';
  mensaje = '';
  login = { username: '', password: '' };
  cambio = { passwordActual:'', passwordNueva:'', confirmacion:'' };
  cambioAbierto = false;
  menuAbierto = false;
  destinoMenuPendiente: Vista | null = null;
  expira = '';
  datos: Fila[] = [];
  referencias: Partial<Record<Modulo, Fila[]>> = {};
  opcionesCotizacion: OpcionesCliente = {contactos: [], direcciones: []};
  escribiendoCliente = false;
  escribiendoConcepto = false;
  consulta = '';
  filtroCliente = '';
  filtro = '';
  desde = '';
  hasta = '';
  orden = 'id';
  direccion = 'desc';
  pagina = 0;
  totalPaginas = 0;
  total = 0;
  formulario: Fila | null = null;
  editando: Fila | null = null;
  cotizacion: Fila | null = null;
  detalles: Fila[] = [];
  comentarioInterno = '';
  pestanaCotizaciones: 'todas' | 'seguimiento' = 'todas';
  bandejaSeguimiento: Bandeja = {hoy: '', pendientes: []};
  historialSeguimiento: Gestion[] = [];
  responsablesSeguimiento: Responsable[] = [];
  formularioSeguimiento: FormularioSeguimiento | null = null;
  private seguimientoInicial = '';
  detalle: Fila | null = null;
  idDetalle: number | null = null;
  reseteando: Fila | null = null;
  claveTemporal = '';
  plantillasAlcance: PlantillaAlcance[] = [];
  plantillaSeleccionada: number | null = null;
  mostrarPlantillas = false;
  private plantillasInsertadas = new Set<number>();
  confirmacion: { titulo: string; mensaje: string; accion: () => Promise<void> } | null = null;
  resumen = {cotizaciones: 0, clientes: 0};
  recientes: Fila[] = [];

  get admin(): boolean { return this.sesion.perfil()?.rol === 'ADMINISTRADOR'; }
  get modulo(): Modulo {
    return this.vista === 'inicio' || this.vista === 'equipos-alquileres' ? 'cotizaciones' : this.vista;
  }
  get editable(): boolean { return this.admin || !['servicios','productos','usuarios','plantillas-alcance'].includes(this.vista); }
  get enCotizacion(): boolean {
    return this.vista === 'cotizaciones' && (this.formulario !== null || this.cotizacion !== null);
  }

  get hayCambios(): boolean {
    return this.cambioPendiente(this.nuevoCliente, this.nuevoClienteInicial)
      || this.cambioPendiente(this.formulario, this.formularioInicial)
      || !!this.alquileresVista()?.hayCambios
      || this.cambioPendiente(this.formularioSeguimiento, this.seguimientoInicial)
      || this.cambioPendiente(this.detalle, this.detalleInicial)
      || (this.cotizacion !== null && this.comentarioInterno !== (this.cotizacion['comentarioInterno'] ?? ''))
      || (this.reseteando !== null && this.claveTemporal.length > 0)
      || (this.cambioAbierto && Object.values(this.cambio).some(Boolean));
  }

  @HostListener('window:beforeunload', ['$event'])
  protegerRecarga(event: BeforeUnloadEvent) {
    if (this.hayCambios) event.preventDefault();
  }

  private cambioPendiente(datos: Fila | null, inicial: string): boolean {
    return datos !== null && JSON.stringify(datos) !== inicial;
  }

  private aceptarSalida(): boolean {
    return !this.ocupado
      && !this.alquileresVista()?.ocupado
      && (!this.hayCambios || window.confirm('Hay cambios sin guardar. ¿Quieres descartarlos?'));
  }

  abrirMenu() {
    this.menuAbierto = true;
    this.mostrarEncabezado('cerrar-menu-movil');
  }

  cerrarMenu(restaurarFoco = true) {
    if (!this.menuAbierto) return;
    this.menuAbierto = false;
    this.destinoMenuPendiente = null;
    if (restaurarFoco) this.mostrarEncabezado('abrir-menu-movil');
  }

  @HostListener('document:keydown.escape')
  cerrarMenuConEscape() {
    if (this.destinoMenuPendiente) this.cancelarSalidaMenu();
    else this.cerrarMenu();
  }

  cancelarSalidaMenu() {
    this.destinoMenuPendiente = null;
    this.mostrarEncabezado('cerrar-menu-movil');
  }

  confirmarSalidaMenu() {
    const destino = this.destinoMenuPendiente;
    this.destinoMenuPendiente = null;
    if (destino) return this.navegar(destino, true);
  }

  @HostListener('window:resize')
  ajustarMenuAlRedimensionar() {
    if (!window.matchMedia('(max-width: 680px)').matches) this.cerrarMenu(false);
  }

  abrirCambioClave() {
    if (!this.aceptarSalida()) return;
    this.cerrarMenu(false);
    this.cerrarEdicion();
    this.cambioAbierto = true;
    this.mostrarEncabezado('cambio-clave');
  }

  cancelarCambioClave() {
    if (!this.aceptarSalida()) return;
    this.cambio = {passwordActual:'', passwordNueva:'', confirmacion:''};
    this.cambioAbierto = false;
    this.limpiarValidacion();
  }

  volverAlListado(descartar = false) {
    if (!descartar && !this.aceptarSalida()) return;
    return this.ejecutar(async () => {
      this.cerrarMenu(false);
      this.cerrarEdicion();
      this.mostrarEncabezado('titulo-listado');
      await this.cargarLista();
    });
  }

  cancelarFormulario() {
    if (!this.aceptarSalida()) return;
    this.formulario = null;
    this.editando = null;
    this.limpiarValidacion();
    if (this.vista === 'cotizaciones' && !this.cotizacion) {
      return this.volverAlListado();
    }
    this.mostrarEncabezado(this.cotizacion ? 'titulo-cotizacion' : 'titulo-listado');
  }

  cancelarDetalle() {
    if (this.ocupado || (this.cambioPendiente(this.detalle, this.detalleInicial)
        && !window.confirm('Hay cambios sin guardar en este ítem. ¿Quieres descartarlos?'))) return;
    this.detalle = null;
    this.idDetalle = null;
    this.limpiarValidacion();
    this.mostrarEncabezado('titulo-items');
  }

  cancelarRestablecimiento() {
    if (!this.aceptarSalida()) return;
    this.reseteando = null;
    this.claveTemporal = '';
    this.limpiarValidacion();
  }

  private mostrarEncabezado(id: string) {
    afterNextRender(() => {
      const encabezado = document.getElementById(id);
      encabezado?.focus({preventScroll:true});
      encabezado?.scrollIntoView({block:'start'});
    }, {injector:this.injector});
    this.cdr.markForCheck();
  }

  mensajeCampo(control?: AbstractControl, campo = ''): string {
    const error = campo === 'clienteId'
      ? this.erroresCampo['cliente.id'] || this.erroresCampo['cliente']
      : this.erroresCampo[campo];
    if (error) return error;
    if (!control?.touched || !control.errors) return '';
    const errores = control.errors;
    if (errores['required']) return 'Completa este campo.';
    if (errores['email']) return 'Escribe un correo válido.';
    if (errores['pattern'] && campo === 'ruc') return 'El RUC debe tener 11 dígitos.';
    if (errores['minlength']) return 'Mínimo ' + errores['minlength'].requiredLength + ' caracteres.';
    if (errores['maxlength']) return 'Máximo ' + errores['maxlength'].requiredLength + ' caracteres.';
    if (errores['min']) return 'Debe ser igual o mayor que ' + errores['min'].min + '.';
    if (errores['max']) return 'Debe ser igual o menor que ' + errores['max'].max + '.';
    return '';
  }

  corregirCampo(campo: string) {
    if (campo === 'clienteId') {
      delete this.erroresCampo['cliente.id'];
      delete this.erroresCampo['cliente'];
    }
    if (campo === 'clienteId') {
      delete this.erroresCampo['cliente.id'];
      delete this.erroresCampo['cliente'];
    }
    delete this.erroresCampo[campo];
  }

  private limpiarValidacion() {
    this.error = '';
    this.erroresCampo = {};
    this.conflictoEdicion = null;
  }

  get campos(): Campo[] {
    return CAMPOS[this.modulo].filter(c => !(this.modulo === 'cotizaciones' && this.formulario?.['pdfAdjunto'] && c.key === 'alcanceServicio'))
      .filter(c => this.modulo !== 'usuarios' ||
      (this.editando ? !['username','claveTemporal'].includes(c.key) : c.key !== 'activo'));
  }

  async ngOnInit() {
    try {
      const acceso = await this.get<Acceso>('/api/auth/me');
      this.abrirSesion(acceso);
      if (!acceso.usuario.requiereCambioClave) await this.cargarInicio();
    } catch (e) {
      if (!(e instanceof HttpErrorResponse && e.status === 401)) this.error = this.errorDe(e);
    } finally {
      this.iniciando = false;
      this.cdr.markForCheck();
    }
  }

  private abrirSesion(acceso: Acceso) {
    this.sesion.perfil.set(acceso.usuario);
    this.sesion.aviso.set('');
    this.expira = acceso.sesion.expiraAbsolutamenteEn;
    this.cambioAbierto = acceso.usuario.requiereCambioClave;
  }

  async ingresar() {
    await this.ejecutar(async () => {
      await this.csrf();
      const acceso = await firstValueFrom(this.http.post<Acceso>('/api/auth/login', this.login));
      this.abrirSesion(acceso);
      this.vista = 'inicio';
      if (!acceso.usuario.requiereCambioClave) await this.cargarInicio();
    });
    this.login.password = '';
    this.cdr.markForCheck();
  }

  salir(todas = false) {
    if (!this.aceptarSalida()) return;
    return this.ejecutar(async () => {
      await this.csrf();
      await firstValueFrom(this.http.post('/api/auth/' + (todas ? 'logout-todas' : 'logout'), {}));
      this.limpiarSesion(todas ? 'Se cerraron todas tus sesiones.' : 'Sesión cerrada.');
    });
  }

  cambiarClave() {
    return this.ejecutar(async () => {
      if (this.cambio.passwordNueva !== this.cambio.confirmacion) throw new Error('Las contraseñas nuevas no coinciden.');
      await this.csrf();
      await firstValueFrom(this.http.post('/api/auth/cambiar-clave', {
        passwordActual: this.cambio.passwordActual, passwordNueva: this.cambio.passwordNueva
      }));
      this.limpiarSesion('Contraseña actualizada. Ingresa con tu nueva contraseña.');
    });
  }

  private limpiarSesion(aviso: string) {
    this.dialogoDatosActuales?.close();
    this.datosActuales = null;
    this.cerrarMenu(false);
    this.sesion.perfil.set(null);
    this.sesion.aviso.set(aviso);
    this.datos = [];
    this.recientes = [];
    this.referencias = {};
    this.resumen = {cotizaciones:0, clientes:0};
    this.cerrarEdicion();
    this.cambio = { passwordActual:'', passwordNueva:'', confirmacion:'' };
    this.cambioAbierto = false;
  }

  navegar(vista: Vista, descartar = false) {
    if (this.ocupado || this.alquileresVista()?.ocupado) return;
    if (this.menuAbierto && this.hayCambios && !descartar) {
      this.destinoMenuPendiente = vista;
      this.mostrarEncabezado('continuar-editando-menu');
      return;
    }
    if (vista === 'cotizaciones' && this.enCotizacion && !this.cambioAbierto) return this.volverAlListado(descartar);
    if (!descartar && !this.aceptarSalida()) return;
    return this.ejecutar(async () => {
      if (this.menuAbierto) {
        this.cerrarMenu(false);
        this.mostrarEncabezado(vista === 'inicio' ? 'titulo-resumen' : 'titulo-listado');
      }
      this.vista = vista;
      this.alquilerCotizacionId = null;
      this.cambioAbierto = false;
      this.cambio = {passwordActual:'', passwordNueva:'', confirmacion:''};
      this.cerrarEdicion();
      this.consulta = '';
      this.filtroCliente = '';
      this.filtro = '';
      this.desde = '';
      this.hasta = '';
      this.orden = 'id';
      this.direccion = 'desc';
      this.pagina = 0;
      this.datos = [];
      if (vista === 'inicio') await this.cargarInicio();
      else if (vista !== 'equipos-alquileres') await this.cargarLista();
    });
  }

  private async cargarInicio() {
    const [cotizaciones, clientes] = await Promise.all([
      this.get<Pagina>('/api/cotizaciones/buscar?tamano=6&orden=id&direccion=desc'),
      this.get<Pagina>('/api/clientes/buscar?tamano=1'),
    ]);
    this.resumen = {cotizaciones:cotizaciones.totalElementos, clientes:clientes.totalElementos};
    this.recientes = cotizaciones.contenido;
  }

  buscar() { this.pagina = 0; return this.ejecutar(() => this.cargarLista()); }

  limpiarFiltrosCotizaciones() {
    this.consulta = '';
    this.filtroCliente = '';
    this.filtro = '';
    this.desde = '';
    this.hasta = '';
    this.orden = 'id';
    this.direccion = 'desc';
    return this.buscar();
  }

  paginar(delta: number) {
    return this.ejecutar(async () => {
      this.pagina = Math.max(0, this.pagina + delta);
      await this.cargarLista();
    });
  }

  private async cargarLista() {
    const modulo = this.modulo;
    if (modulo === 'cotizaciones' && this.pestanaCotizaciones === 'seguimiento') {
      this.bandejaSeguimiento = await this.get<Bandeja>('/api/cotizaciones/seguimiento');
      return;
    }
    if (modulo === 'plantillas-alcance') {
      const lista = await this.get<PlantillaAlcance[]>('/api/plantillas-alcance');
      const q = this.consulta.trim().toLowerCase();
      this.datos = lista.filter(plantilla => plantilla.nombre.toLowerCase().includes(q));
      this.total = this.datos.length;
      this.totalPaginas = 1;
      return;
    }
    if (modulo === 'usuarios') {
      const lista = await this.get<Fila[]>('/api/usuarios');
      const q = this.consulta.trim().toLowerCase();
      this.datos = lista.filter(u => (u.username + ' ' + u.nombreCompleto).toLowerCase().includes(q));
      this.total = this.datos.length;
      this.totalPaginas = 1;
      return;
    }
    const params = new URLSearchParams({pagina:String(this.pagina),tamano:'12',orden:this.orden,direccion:this.direccion});
    if (this.consulta.trim()) params.set(modulo === 'cotizaciones' ? 'codigo' : 'texto', this.consulta.trim());
    if (this.filtro) params.set(modulo === 'cotizaciones' ? 'estado' : 'activo', this.filtro);
    if (modulo === 'cotizaciones' && this.filtroCliente.trim()) params.set('cliente', this.filtroCliente.trim());
    if (modulo === 'cotizaciones' && this.desde) params.set('fechaDesde', this.desde);
    if (modulo === 'cotizaciones' && this.hasta) params.set('fechaHasta', this.hasta);
    const page = await this.get<Pagina>('/api/' + modulo + '/buscar?' + params.toString());
    this.datos = page.contenido;
    this.total = page.totalElementos;
    this.totalPaginas = page.totalPaginas;
    if (!this.datos.length && this.pagina > 0) {
      this.pagina = Math.max(0, this.totalPaginas - 1);
      await this.cargarLista();
    }
  }

  editar(fila?: Fila, modulo = this.modulo, insertarAlcances = false) {
    if (!this.aceptarSalida()) return;
    return this.ejecutar(async () => {
      if (fila && (modulo === 'clientes' || modulo === 'cotizaciones')) {
        fila = await this.get<Fila>('/api/' + modulo + '/' + fila['id']);
      }
      if (modulo === 'cotizaciones') this.referencias.clientes = (await this.get<Fila[]>('/api/clientes'))
        .filter(cliente => cliente['activo'] || cliente['id'] === fila?.['cliente']?.id);
      if (modulo === 'cotizaciones') {
        const [plantillas, items, opciones] = await Promise.all([
          this.get<PlantillaAlcance[]>('/api/plantillas-alcance'),
          fila ? this.get<Fila[]>('/api/detalles-cotizacion/cotizacion/' + encodeURIComponent(fila['codigo'])) : Promise.resolve([]),
          this.cargarOpcionesCliente(fila?.['cliente']?.id ?? null)
        ]);
        this.vista = modulo;
        if (this.cotizacion?.['id'] !== fila?.['id'] || !fila) this.cerrarEdicion();
        else {
          this.detalle = null;
          this.comentarioInterno = this.cotizacion?.['comentarioInterno'] ?? '';
        }
        this.detalles = items;
        this.opcionesCotizacion = opciones;
        this.plantillasAlcance = plantillas;
        this.plantillaSeleccionada = null;
        this.mostrarPlantillas = insertarAlcances;
        this.plantillasInsertadas.clear();
      }
      if (modulo === 'plantillas-alcance') {
        const [servicios, productos] = await Promise.all([
          this.get<Fila[]>('/api/servicios'),
          this.get<Fila[]>('/api/productos')
        ]);
        this.referencias.servicios = servicios;
        this.referencias.productos = productos;
      }
      this.escribiendoCliente = false;
      const opcionesFicha = modulo === 'clientes' ? await this.cargarOpcionesCliente(fila?.['id'] ?? null) : null;
      this.archivoPdf = null;
      this.editando = fila ?? null;
      this.reseteando = null;
      this.formulario = fila ? {...fila, clienteId:fila['cliente']?.id ?? null} : {
        activo:true, vigenciaDias:15, rol:'COMERCIAL', tipo:'SERVICIO',
        clienteId:null
      };
      if (opcionesFicha) {
        this.formulario['opciones'] = opcionesFicha;
      }
      if (modulo === 'cotizaciones') {
        this.formulario['fechaEmision'] = fila?.['fechaEmision'] ?? fechaActualLima();
        this.formulario['pdfAdjunto'] = fila?.['pdfAdjunto'] ?? false;
        this.formulario['referenciaPdf'] = fila?.['referenciaPdf'] ?? '';
        this.formulario['subtotal'] = fila?.['subtotal'] ?? 0;
        this.formulario['igv'] = fila?.['igv'] ?? 0;
        this.formulario['total'] = fila?.['total'] ?? 0;
        this.formulario['contactoId'] = fila?.['contactoId'] ?? 0;
        this.formulario['direccionId'] = fila?.['direccionId'] ?? 0;
      }
      if (modulo === 'plantillas-alcance') {
        for (const tipo of this.catalogosPlantilla) {
          const disponibles = new Set(this.referencias[tipo]?.map(item => item['id']));
          this.formulario[tipo] = (fila?.[tipo] ?? []).filter((id: number) => disponibles.has(id));
        }
      }
      this.formularioInicial = JSON.stringify(this.formulario);
      this.mostrarEncabezado('titulo-formulario');
    });
  }

  alternarPdfAdjunto() {
    if (!this.formulario || this.ocupado) return;
    if (!this.formulario['pdfAdjunto'] && this.detalles.length) {
      this.error = 'Quita los ítems antes de adjuntar una propuesta en PDF.';
      return;
    }
    this.formulario['pdfAdjunto'] = !this.formulario['pdfAdjunto'];
    this.limpiarValidacion();
  }

  seleccionarArchivoPdf(evento: Event) {
    const input = evento.target as HTMLInputElement;
    const archivo = input.files?.[0] ?? null;
    this.limpiarValidacion();
    if (archivo && (archivo.size === 0 || archivo.size > 15 * 1024 * 1024 || !archivo.name.toLowerCase().endsWith('.pdf'))) {
      this.error = 'Selecciona un PDF de hasta 15 MB.';
      input.value = '';
      return;
    }
    this.archivoPdf = archivo;
    if (archivo && this.formulario) this.formulario['archivoSeleccionado'] = archivo.name + ':' + archivo.size + ':' + archivo.lastModified;
  }

  actualizarResumenPdf(recalcularIgv: boolean) {
    const f = this.formulario;
    if (!f) return;
    if (recalcularIgv) f['igv'] = Math.round((Number(f['subtotal']) || 0) * 18) / 100;
    f['total'] = Math.round(((Number(f['subtotal']) || 0) + (Number(f['igv']) || 0)) * 100) / 100;
  }

  guardar() {
    return this.ejecutar(async () => {
      if (!this.formulario) return;
      const modulo = this.modulo;
      const f = this.formulario;
      const body: Fila = {};
      if (this.editando && (modulo === 'clientes' || modulo === 'cotizaciones')) body['version'] = f['version'];
      for (const campo of this.campos) {
        if (f[campo.key] !== undefined) body[campo.key] = f[campo.key];
      }
      if (modulo === 'cotizaciones') {
        if (!f['clienteId'] || this.escribiendoCliente) return;
        body['cliente'] = {id:f['clienteId']}; delete body['clienteId'];
        body['contactoId'] = f['contactoId'];
        body['direccionId'] = f['direccionId'];
        if (!body['fechaEmision']) delete body['fechaEmision'];
      }
      if (modulo === 'clientes') {
        body['opciones'] = f['opciones'];
        if (this.editando) body['nombreComercial'] = this.editando['nombreComercial'];
      }
      if (modulo === 'plantillas-alcance') {
        body['servicios'] = f['servicios'];
        body['productos'] = f['productos'];
      }
      let fila: Fila;
      if (modulo === 'cotizaciones' && (f['pdfAdjunto'] || this.editando?.['pdfAdjunto'])) {
        const datos = new FormData();
        datos.append('datos', new Blob([JSON.stringify({
          cotizacion: body, pdfAdjunto: !!f['pdfAdjunto'], referenciaPdf: f['referenciaPdf'],
          subtotal: f['subtotal'], igv: f['igv'], total: f['total']
        })], {type: 'application/json'}));
        if (f['pdfAdjunto'] && this.archivoPdf) datos.append('archivo', this.archivoPdf);
        fila = await this.escribir<Fila>(this.editando ? 'PUT' : 'POST',
          '/api/cotizaciones' + (this.editando ? '/' + this.editando['id'] : '') + '/pdf-adjunto', datos);
      } else {
        fila = await this.escribir<Fila>(this.editando ? 'PUT' : 'POST',
          '/api/' + modulo + (this.editando ? '/' + this.editando['id'] : ''), body);
      }
      this.archivoPdf = null;
      this.formulario = null;
      this.editando = null;
      this.mensaje = 'Registro guardado.';
      if (modulo === 'cotizaciones') {
        if (this.cotizacion?.['id'] !== fila['id']) {
          this.detalles = [];
          this.comentarioInterno = fila['comentarioInterno'] ?? '';
        }
        this.cotizacion = fila;
        this.mostrarEncabezado('titulo-cotizacion');
        await this.cargarCotizacion(fila['id']);
      } else {
        await this.cargarLista();
      }
    });
  }

  eliminar(fila: Fila) {
    this.confirmacion = {
      titulo:'Eliminar registro', mensaje:'¿Quieres eliminar ' + this.nombre(fila) + '?',
      accion:async () => {
        await this.escribir('DELETE', '/api/' + this.modulo + '/' + fila['id']);
        if (this.cotizacion?.['id'] === fila['id']) this.cotizacion = null;
        await this.cargarLista();
        this.mensaje = 'Registro eliminado.';
      }
    };
  }

  alternarAsociacion(tipo: 'servicios' | 'productos', id: number, incluir: boolean) {
    if (!this.formulario) return;
    const ids: number[] = this.formulario[tipo];
    this.formulario[tipo] = incluir ? [...ids, id] : ids.filter(valor => valor !== id);
  }

  get sugerenciasAlcance(): PlantillaAlcance[] {
    const servicios = new Set(this.detalles.map(item => item['servicio']?.id));
    const productos = new Set(this.detalles.map(item => item['producto']?.id));
    return this.plantillasAlcance.filter(plantilla =>
      plantilla.servicios.some(id => servicios.has(id)) || plantilla.productos.some(id => productos.has(id)));
  }

  get opcionesPlantilla(): OpcionSelector[] {
    return this.plantillasAlcance.map(p => ({id: p.id, etiqueta: p.nombre, deshabilitada: this.yaInsertada(p)}));
  }

  yaInsertada(plantilla: PlantillaAlcance): boolean {
    const alcance = textoPlano(String(this.formulario?.['alcanceServicio'] ?? '')).replace(/\r\n/g, '\n').trim();
    const texto = textoPlano(plantilla.texto).replace(/\r\n/g, '\n').trim();
    return this.plantillasInsertadas.has(plantilla.id) || ('\n' + alcance + '\n').includes('\n' + texto + '\n');
  }

  insertarPlantilla(id: number | null) {
    const plantilla = this.plantillasAlcance.find(opcion => opcion.id === id);
    if (!this.formulario || !plantilla || this.yaInsertada(plantilla)) return;
    const actual = String(this.formulario['alcanceServicio'] ?? '').trimEnd();
    this.formulario['alcanceServicio'] = combinarTextos(actual, plantilla.texto);
    this.plantillasInsertadas.add(plantilla.id);
    this.corregirCampo('alcanceServicio');
    this.mensaje = 'Alcances insertados. Guarda la cotización para aplicar el texto.';
  }

  confirmar() {
    const accion = this.confirmacion?.accion;
    this.confirmacion = null;
    if (accion) return this.ejecutar(accion);
    return Promise.resolve();
  }

  restablecer(fila: Fila) {
    if (!this.aceptarSalida()) return;
    this.limpiarValidacion();
    this.formulario = null;
    this.reseteando = fila;
    this.claveTemporal = '';
  }

  guardarRestablecimiento() {
    return this.ejecutar(async () => {
      if (!this.reseteando) return;
      await this.escribir('POST', '/api/usuarios/' + this.reseteando['id'] + '/restablecer-clave',
        {claveTemporal:this.claveTemporal});
      this.reseteando = null;
      this.claveTemporal = '';
      this.mensaje = 'Contraseña temporal actualizada.';
      await this.cargarLista();
    });
  }

  abrirCotizacion(fila: Fila, gestionar = false) {
    if (!this.aceptarSalida()) return;
    return this.ejecutar(async () => {
      await this.cargarCotizacion(fila['id'], true);
      this.vista = 'cotizaciones';
      this.formulario = null;
      this.editando = null;
      this.mostrarEncabezado('titulo-cotizacion');
      if (gestionar && this.seguimientoActivo) await this.prepararSeguimiento('gestionar');
      else if (gestionar) this.mensaje = 'Este seguimiento ya fue cerrado.';
    });
  }

  private async cargarCotizacion(id: number, recargarComentario = false) {
    const cotizacion = await this.get<Fila>('/api/cotizaciones/' + id);
    const [detalles, historial] = await Promise.all([
      this.get<Fila[]>('/api/detalles-cotizacion/cotizacion/' + encodeURIComponent(cotizacion['codigo'])),
      this.get<Gestion[]>('/api/cotizaciones/' + id + '/seguimiento')
    ]);
    this.detalles = detalles;
    this.historialSeguimiento = historial;
    this.formularioSeguimiento = null;
    if (recargarComentario || this.cotizacion?.['id'] !== id) this.comentarioInterno = cotizacion['comentarioInterno'] ?? '';
    this.cotizacion = cotizacion;
    this.detalle = null;
    this.idDetalle = null;
  }

  get permiteRegistrarAlquiler(): boolean {
    return this.cotizacion?.['estado'] === 'ACEPTADA'
      && this.detalles.some(item => item['cantidadEquipos'] != null && item['diasAlquiler'] != null);
  }

  abrirAlquilerCotizacion() {
    if (!this.cotizacion || !this.aceptarSalida()) return;
    this.alquilerCotizacionId = this.cotizacion['id'];
    this.cerrarEdicion();
    this.vista = 'equipos-alquileres';
    this.mostrarEncabezado('titulo-listado');
  }

  cambiarPestanaCotizaciones(pestana: 'todas' | 'seguimiento') {
    if (this.pestanaCotizaciones === pestana || !this.aceptarSalida()) return;
    return this.ejecutar(async () => {
      this.cerrarEdicion();
      this.pestanaCotizaciones = pestana;
      await this.cargarLista();
    });
  }

  get seguimientoActivo(): Gestion | null {
    const ultimo = this.historialSeguimiento[0];
    return ultimo?.fecha && this.cotizacion?.['estado'] === 'ENVIADA' ? ultimo : null;
  }

  urgenciaSeguimiento(fecha: string | null): string {
    if (!fecha) return '';
    if (fecha < this.bandejaSeguimiento.hoy) return 'Atrasado';
    return fecha === this.bandejaSeguimiento.hoy ? 'Hoy' : 'Próximo';
  }

  abrirFormularioSeguimiento(modo: FormularioSeguimiento['modo']) {
    return this.ejecutar(() => this.prepararSeguimiento(modo));
  }

  private async prepararSeguimiento(modo: FormularioSeguimiento['modo']) {
    if (modo !== 'cerrar') {
      this.responsablesSeguimiento = await this.get<Responsable[]>('/api/cotizaciones/seguimiento/responsables');
    }
    const actual = this.seguimientoActivo;
    const responsable = this.responsablesSeguimiento.find(r => r.id === actual?.responsableId);
    this.formularioSeguimiento = {
      modo, fecha: actual?.fecha ?? fechaActualLima(), accion: actual?.accion ?? '', nota: '',
      responsableId: responsable?.id ?? this.sesion.perfil()?.id ?? null
    };
    this.seguimientoInicial = JSON.stringify(this.formularioSeguimiento);
    this.mostrarEncabezado('titulo-formulario-seguimiento');
  }

  cancelarSeguimiento() {
    if (this.ocupado || (this.cambioPendiente(this.formularioSeguimiento, this.seguimientoInicial)
        && !window.confirm('¿Quieres descartar los cambios del seguimiento?'))) return;
    this.formularioSeguimiento = null;
    this.mostrarEncabezado('titulo-seguimiento');
  }

  guardarSeguimiento() {
    return this.ejecutar(async () => {
      if (!this.cotizacion || !this.formularioSeguimiento) return;
      const f = this.formularioSeguimiento;
      const id = this.cotizacion['id'];
      const url = '/api/cotizaciones/' + id + '/seguimiento';
      const ultimoId = this.historialSeguimiento[0]?.id ?? null;
      const cerrar = f.modo === 'cerrar';
      await this.escribir('POST', url + (cerrar ? '/cerrar' : ''), cerrar ? {ultimoId, nota: f.nota.trim()}
        : {ultimoId, nota: f.nota.trim(), fecha: f.fecha, accion: f.accion.trim(), responsableId: f.responsableId});
      this.formularioSeguimiento = null;
      this.historialSeguimiento = await this.get<Gestion[]>(url);
      this.mensaje = cerrar ? 'Seguimiento cerrado.' : 'Seguimiento guardado.';
      this.mostrarEncabezado('titulo-seguimiento');
    });
  }

  guardarComentario() {
    return this.ejecutar(async () => {
      if (!this.cotizacion) return;
      const id = this.cotizacion['id'];
      const actualizada = await this.escribir<Fila>('PATCH', '/api/cotizaciones/' + id + '/comentario-interno',
        {comentarioInterno: this.comentarioInterno, version: this.cotizacion['version']});
      if (this.cotizacion?.['id'] === id) {
        this.cotizacion = actualizada;
        this.comentarioInterno = actualizada['comentarioInterno'] ?? '';
      }
      this.mensaje = 'Comentario interno guardado.';
    });
  }

  editarDetalle(fila?: Fila) {
    if (this.ocupado || (this.cambioPendiente(this.detalle, this.detalleInicial)
        && !window.confirm('Hay cambios sin guardar en este ítem. ¿Quieres descartarlos?'))) return;
    return this.ejecutar(async () => {
      const [servicios, productos] = await Promise.all([this.get<Fila[]>('/api/servicios'), this.get<Fila[]>('/api/productos')]);
      this.referencias.servicios = servicios;
      this.referencias.productos = productos;
      this.escribiendoConcepto = false;
      this.idDetalle = fila?.['id'] ?? null;
      const servicioAlquiler = this.referencias.servicios?.some(concepto =>
        concepto['id'] === fila?.['servicio']?.id && concepto['tipo'] === 'ALQUILER');
      this.detalle = fila ? {tipo:fila['servicio'] ? 'servicios' : 'productos',
        conceptoId:fila['servicio']?.id ?? fila['producto']?.id, descripcion:fila['descripcion'],
        cantidad:fila['cantidad'], precioUnitario:fila['precioUnitario'],
        alquiler:servicioAlquiler || fila['cantidadEquipos'] != null,
        cantidadEquipos:fila['cantidadEquipos'] ?? null, diasAlquiler:fila['diasAlquiler'] ?? null,
        tipoDescuento:fila['tipoDescuento'], valorDescuento:fila['valorDescuento']} :
        {tipo:'servicios', conceptoId:null, descripcion:'', cantidad:1, alquiler:false, cantidadEquipos:null, diasAlquiler:null, precioUnitario:0, tipoDescuento:'NINGUNO', valorDescuento:0};
      this.detalleInicial = JSON.stringify(this.detalle);
      this.mostrarEncabezado('titulo-detalle');
    });
  }

  get clientesParaSeleccion(): OpcionSelector[] {
    return (this.referencias.clientes ?? []).map(c => ({
      id: c['id'],
      etiqueta: [c['razonSocial'], c['ruc']].filter(Boolean).join(' · ')
    }));
  }

  get conceptosParaSeleccion(): OpcionSelector[] {
    return this.catalogoDetalle().map(c => ({
      id: c['id'],
      etiqueta: c['nombre'] + (c['tipo'] === 'ALQUILER' ? ' · Alquiler' : ''),
      busqueda: c['nombre']
    }));
  }

  clienteSeleccionado(): Fila | undefined {
    return this.referencias.clientes?.find(cliente => cliente['id'] === this.formulario?.['clienteId']);
  }

  private cargarOpcionesCliente(id: number | null): Promise<OpcionesCliente> {
    return id === null ? Promise.resolve({contactos: [], direcciones: []})
      : this.get<OpcionesCliente>('/api/clientes/' + id + '/opciones');
  }

  cambiarClienteCotizacion(id: number | null) {
    if (!this.formulario || this.formulario['clienteId'] === id) return;
    const formulario = this.formulario;
    const anterior = formulario['clienteId'];
    return this.ejecutar(async () => {
      formulario['clienteId'] = id;
      try {
        this.opcionesCotizacion = await this.cargarOpcionesCliente(id);
      } catch (e) {
        formulario['clienteId'] = anterior;
        throw e;
      }
      const opciones = this.opcionesCotizacion;
      formulario['contactoId'] = opciones.contactos.find(o => o.predeterminada)?.id ?? 0;
      formulario['direccionId'] = opciones.direcciones.find(o => o.predeterminada)?.id ?? 0;
    });
  }

  crearClienteDesdeCotizacion() {
    if (!this.formulario || this.modulo !== 'cotizaciones' || this.ocupado) return;
    this.limpiarValidacion();
    this.nuevoCliente = {
      razonSocial: '', ruc: '', nombreContacto: '', telefono: '', correo: '', direccion: '',
      activo: true, opciones: {contactos: [], direcciones: []}
    };
    this.nuevoClienteInicial = JSON.stringify(this.nuevoCliente);
    const dialogo = this.dialogo.open(this.plantillaNuevoCliente(), {
      width: '720px',
      maxWidth: 'calc(100vw - 32px)',
      ariaLabelledBy: 'titulo-nuevo-cliente',
      disableClose: true
    });
    this.dialogoNuevoCliente = dialogo;
    dialogo.keydownEvents().subscribe(evento => {
      if (evento.key === 'Escape') this.cancelarNuevoCliente();
    });
  }

  cancelarNuevoCliente() {
    if (this.ocupado) return;
    this.cerrarNuevoCliente();
    this.limpiarValidacion();
  }

  private cerrarNuevoCliente() {
    this.dialogoNuevoCliente?.close();
    this.dialogoNuevoCliente = null;
    this.nuevoCliente = null;
  }

  guardarNuevoCliente() {
    const datos = this.nuevoCliente;
    const cotizacion = this.formulario;
    if (!datos || !cotizacion || this.modulo !== 'cotizaciones' || this.ocupado) return;
    this.guardandoNuevoCliente.set(true);
    return this.ejecutar(async () => {
      // Si el alta terminó y falló la carga de contactos, reintenta la selección sin crear otro cliente.
      let cliente: Fila = datos['registroGuardado'];
      if (!cliente) {
        cliente = await this.escribir<Fila>('POST', '/api/clientes', {
          razonSocial: String(datos['razonSocial']).trim(), ruc: datos['ruc'],
          nombreContacto: String(datos['nombreContacto']).trim(), telefono: datos['telefono'],
          correo: datos['correo'], direccion: datos['direccion'], activo: true, opciones: datos['opciones']
        });
        datos['registroGuardado'] = cliente;
        this.referencias.clientes = [...(this.referencias.clientes ?? []), cliente];
      }
      const opciones = await this.cargarOpcionesCliente(cliente['id']);
      this.opcionesCotizacion = opciones;
      cotizacion['clienteId'] = cliente['id'];
      cotizacion['contactoId'] = opciones.contactos.find(opcion => opcion.predeterminada)?.id ?? 0;
      cotizacion['direccionId'] = opciones.direcciones.find(opcion => opcion.predeterminada)?.id ?? 0;
      this.escribiendoCliente = false;
      this.cerrarNuevoCliente();
      this.mensaje = 'Cliente creado y seleccionado.';
    }).finally(() => this.guardandoNuevoCliente.set(false));
  }

  agregarOpcionCliente(opciones: OpcionesCliente, grupo: keyof OpcionesCliente) {
    const opcion = {nombre: '', predeterminada: false};
    if (grupo === 'contactos') opciones.contactos.push(opcion);
    else opciones.direcciones.push({...opcion, direccion: ''});
  }

  predeterminarOpcion(opciones: OpcionesCliente, grupo: keyof OpcionesCliente, indice: number) {
    opciones[grupo].forEach((opcion, i) => opcion.predeterminada = i === indice);
  }

  readonly esPredeterminada = (opcion: OpcionCliente) => opcion.predeterminada;

  tieneId(id: number) {
    return (opcion: OpcionCliente) => opcion.id === id;
  }

  conceptoSeleccionado(): Fila | undefined {
    return this.catalogoDetalle().find(concepto => concepto['id'] === this.detalle?.['conceptoId']);
  }

  cambiarTipoDetalle(tipo: 'servicios' | 'productos') {
    if (!this.detalle) return;
    this.detalle['tipo'] = tipo;
    this.detalle['conceptoId'] = null;
    this.detalle['alquiler'] = false;
    this.detalle['cantidadEquipos'] = null;
    this.detalle['diasAlquiler'] = null;
    this.escribiendoConcepto = false;
  }

  private catalogoDetalle(): Fila[] {
    if (!this.detalle) return [];
    return (this.referencias[this.detalle['tipo'] as Modulo] ?? [])
      .filter(f => f['activo'] || f['id'] === this.detalle?.['conceptoId']);
  }

  get importeAlquiler(): {bruto: number; descuento: number; neto: number} | null {
    const d = this.detalle;
    if (!d?.['alquiler']) return null;
    const equipos = d['cantidadEquipos'];
    const dias = d['diasAlquiler'];
    const tarifa = this.centimos(d['precioUnitario']);
    const tipo = d['tipoDescuento'];
    const valor = tipo === 'NINGUNO' ? 0n : this.centimos(d['valorDescuento']);
    if (!Number.isInteger(equipos) || equipos < 1 || !Number.isInteger(dias) || dias < 1
        || equipos * dias > 99_999_999 || tarifa === null || valor === null
        || (tipo === 'MONTO' && valor > tarifa) || (tipo === 'PORCENTAJE' && valor > 10_000n)) return null;
    const cantidad = BigInt(equipos) * BigInt(dias);
    const descuentoUnitario = tipo === 'PORCENTAJE' ? (tarifa * valor + 5_000n) / 10_000n : valor;
    const bruto = cantidad * tarifa;
    const descuento = cantidad * descuentoUnitario;
    return {bruto:Number(bruto) / 100, descuento:Number(descuento) / 100, neto:Number(bruto - descuento) / 100};
  }

  private centimos(valor: unknown): bigint | null {
    if (typeof valor !== 'number' || !/^\d{1,10}(\.\d{1,2})?$/.test(String(valor))) return null;
    return BigInt(Math.round(valor * 100));
  }

  seleccionarConcepto(id: number | null) {
    if (!this.detalle) return;
    this.detalle['conceptoId'] = id;
    const f = this.conceptoSeleccionado();
    if (this.detalle['tipo'] === 'servicios') {
      this.detalle['alquiler'] = f?.['tipo'] === 'ALQUILER';
      this.detalle['cantidadEquipos'] = null;
      this.detalle['diasAlquiler'] = null;
    }
    if (f) {
      this.detalle['descripcion'] = f['nombre'];
      this.detalle['precioUnitario'] = f['precioReferencial'];
    }
  }

  crearConceptoDesdeItem(nombre = '') {
    const catalogo = this.detalle?.['tipo'];
    if (!this.admin || this.ocupado || (catalogo !== 'servicios' && catalogo !== 'productos')) return;
    this.limpiarValidacion();
    this.nuevoConcepto = {catalogo, nombre, tipo: 'SERVICIO', precioReferencial: null};
    const dialogo = this.dialogo.open(this.plantillaNuevoConcepto(), {
      width: '480px',
      maxWidth: 'calc(100vw - 32px)',
      ariaLabelledBy: 'titulo-nuevo-concepto',
      disableClose: true
    });
    this.dialogoNuevoConcepto = dialogo;
    dialogo.keydownEvents().subscribe(evento => {
      if (evento.key === 'Escape') this.cancelarNuevoConcepto();
    });
  }

  cancelarNuevoConcepto() {
    if (this.ocupado) return;
    this.cerrarNuevoConcepto();
    this.limpiarValidacion();
  }

  private cerrarNuevoConcepto() {
    this.dialogoNuevoConcepto?.close();
    this.dialogoNuevoConcepto = null;
    this.nuevoConcepto = null;
  }

  guardarNuevoConcepto() {
    const datos = this.nuevoConcepto;
    const item = this.detalle;
    if (!datos || !item || !this.admin || item['tipo'] !== datos.catalogo) return;
    const nombre = datos.nombre.trim();
    if (!nombre || datos.precioReferencial === null || this.centimos(datos.precioReferencial) === null) return;
    return this.ejecutar(async () => {
      const esServicio = datos.catalogo === 'servicios';
      const nuevo = await this.escribir<Fila>('POST', '/api/' + datos.catalogo, {
        nombre, precioReferencial: datos.precioReferencial, activo: true,
        ...(esServicio ? {tipo: datos.tipo} : {})
      });
      const descripcion = String(item['descripcion'] ?? '');
      const descripcionPersonalizada = descripcion.trim() && descripcion !== this.conceptoSeleccionado()?.['nombre'];
      this.referencias[datos.catalogo] = [...(this.referencias[datos.catalogo] ?? []), nuevo];
      this.seleccionarConcepto(nuevo['id']);
      if (descripcionPersonalizada) item['descripcion'] = descripcion;
      this.cerrarNuevoConcepto();
      this.mensaje = (esServicio ? 'Servicio' : 'Producto') + ' creado y seleccionado en el ítem.';
    });
  }

  guardarDetalle() {
    return this.ejecutar(async () => {
      if (!this.detalle?.['conceptoId'] || !this.cotizacion || this.escribiendoConcepto) return;
      const d = this.detalle;
      const id = this.cotizacion['id'];
      const body = {
        cotizacion:{id}, [d['tipo'] === 'servicios' ? 'servicio' : 'producto']:{id:d['conceptoId']},
        descripcion:d['descripcion'], precioUnitario:d['precioUnitario'],
        ...(d['alquiler'] ? {cantidadEquipos:d['cantidadEquipos'], diasAlquiler:d['diasAlquiler']} : {cantidad:d['cantidad']}),
        tipoDescuento:d['tipoDescuento'], valorDescuento:d['tipoDescuento'] === 'NINGUNO' ? 0 : d['valorDescuento']
      };
      await this.escribir(this.idDetalle ? 'PUT' : 'POST',
        '/api/detalles-cotizacion' + (this.idDetalle ? '/' + this.idDetalle : ''), body);
      this.detalle = null;
      await this.cargarCotizacion(id);
      this.mostrarEncabezado('titulo-items');
      this.mensaje = 'Detalle guardado. Totales actualizados.';
    });
  }

  quitarDetalle(fila: Fila) {
    const id = this.cotizacion?.['id'];
    this.confirmacion = {titulo:'Eliminar detalle', mensaje:'¿Quieres quitar esta línea de la cotización?',
      accion:async () => {
        await this.escribir('DELETE', '/api/detalles-cotizacion/' + fila['id']);
        await this.cargarCotizacion(id);
      }};
  }

  cambiarEstado(estado: string) {
    const id = this.cotizacion?.['id'];
    if (!id) return;
    const emitir = estado === 'ENVIADA';
    this.confirmacion = {
      titulo: emitir ? 'Emitir cotización' : 'Cambiar estado',
      mensaje: emitir ? 'La cotización pasará a Enviada y se guardará el PDF oficial. Descárgalo después de emitir para compartirlo con el cliente.'
        : 'La cotización pasará a ' + this.etiqueta(estado) + '.',
      accion:async () => {
        await this.escribir('PATCH','/api/cotizaciones/' + id + '/estado',estado);
        await this.cargarCotizacion(id);
        this.mensaje = emitir ? 'Cotización emitida. Ya puedes descargar el PDF oficial.' : 'Estado actualizado.';
      }};
  }

  rutaPdf(codigo: string): string {
    return '/api/cotizaciones/' + encodeURIComponent(codigo) + '/pdf';
  }

  descargar(fila: Fila) {
    return this.ejecutar(async () => {
      const codigo = fila['codigo'];
      const blob = await firstValueFrom(this.http.get(this.rutaPdf(codigo), {responseType:'blob'}));
      const url = URL.createObjectURL(blob);
      const enlace = document.createElement('a');
      enlace.href = url;
      enlace.download = codigo + '.pdf';
      enlace.click();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
    });
  }

  nombre(fila: Fila) {
    return fila['razonSocial'] ?? fila['codigo'] ?? fila['nombre'] ?? fila['nombreCompleto'] ?? '';
  }

  cantidadVisible(fila: Fila): number {
    return fila['cantidadEquipos'] === 1 ? fila['diasAlquiler'] : (fila['cantidadEquipos'] ?? fila['cantidad']);
  }

  etiqueta(value: string | null | undefined) {
    return value ? value.toLowerCase().replaceAll('_', ' ') : '—';
  }

  cerrarEdicion() {
    this.formulario = null;
    this.editando = null;
    this.cotizacion = null;
    this.detalles = [];
    this.detalle = null;
    this.historialSeguimiento = [];
    this.formularioSeguimiento = null;
    this.reseteando = null;
    this.claveTemporal = '';
    this.confirmacion = null;
  }

  private get<T>(url: string) { return firstValueFrom(this.http.get<T>(url)); }

  private csrf() { return this.get('/api/auth/csrf'); }

  private async escribir<T = unknown>(method: string, url: string, body?: unknown): Promise<T> {
    await this.csrf();
    try {
      return await firstValueFrom(this.http.request<T>(method, url, typeof body === 'string'
        ? {body:JSON.stringify(body),headers:{'Content-Type':'application/json'}}
        : {body}));
    } catch (e) {
      if (e instanceof HttpErrorResponse && e.status === 409 && e.error?.codigo === 'VERSION_DESACTUALIZADA') {
        this.conflictoEdicion = {
          url: url.replace(/\/(pdf-adjunto|comentario-interno)$/, ''),
          tipo: url.startsWith('/api/clientes/') ? 'clientes' : 'cotizaciones'
        };
      }
      throw e;
    }
  }

  private async ejecutar(accion: () => Promise<void>) {
    if (this.ocupado) return;
    this.ocupado = true;
    this.limpiarValidacion();
    this.mensaje = '';
    try { await accion(); }
    catch (e) {
      this.error = this.errorDe(e);
      if (e instanceof HttpErrorResponse && e.status === 400 && e.error && !e.error.mensaje
          && typeof e.error === 'object' && !(e.error instanceof Blob)) {
        this.erroresCampo = Object.fromEntries(Object.entries(e.error).filter((par): par is [string, string] => typeof par[1] === 'string'));
        if (Object.keys(this.erroresCampo).length) this.error = 'Revisa los campos indicados.';
      }
      if (!this.sesion.perfil() && this.sesion.aviso()) this.limpiarSesion(this.sesion.aviso());
    } finally {
      this.ocupado = false;
      this.cdr.markForCheck();
    }
  }

  private errorDe(e: unknown): string {
    if (e instanceof HttpErrorResponse) {
      if (e.status === 0 || e.status === 502 || e.status === 504) return 'No se pudo conectar con el backend. Comprueba que esté iniciado.';
      if (e.error?.mensaje) return e.error.mensaje;
      if (e.error && typeof e.error === 'object' && !(e.error instanceof Blob)) {
        const mensajes = Object.values(e.error).filter(v => typeof v === 'string');
        if (mensajes.length) return mensajes.join(' · ');
      }
      return 'La operación devolvió un error (' + e.status + ').';
    }
    return e instanceof Error ? e.message : 'Ocurrió un error inesperado.';
  }
}

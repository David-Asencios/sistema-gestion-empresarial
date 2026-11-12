import { CurrencyPipe } from '@angular/common';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectorRef, Component, inject, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { firstValueFrom } from 'rxjs';
import { CAMPOS, CANALES, Campo, ESTADOS, ETAPAS, Modulo, TITULOS } from './campos';
import { Perfil, SesionLocal } from './sesion';

type Fila = Record<string, any>;
type Pagina = { contenido: Fila[]; totalElementos: number; totalPaginas: number };
type Acceso = { usuario: Perfil; sesion: { expiraAbsolutamenteEn: string } };

@Component({
  selector: 'app-root',
  imports: [FormsModule, CurrencyPipe, MatButtonModule],
  templateUrl: './app.html'
})
export class App implements OnInit {
  readonly sesion = inject(SesionLocal);
  private readonly http = inject(HttpClient);
  private readonly cdr = inject(ChangeDetectorRef);
  readonly titulos = TITULOS;
  readonly etapas = ETAPAS;
  readonly estados = ESTADOS;
  readonly canales = CANALES;
  readonly modulos: Modulo[] = ['cotizaciones', 'clientes', 'oportunidades', 'servicios', 'productos', 'usuarios'];
  readonly iconos = {cotizaciones:'▤', clientes:'♙', oportunidades:'↗', servicios:'◇', productos:'▦', usuarios:'⚙'};
  vista: 'inicio' | Modulo = 'inicio';
  iniciando = true;
  ocupado = false;
  error = '';
  mensaje = '';
  login = { username: '', password: '' };
  cambio = { passwordActual:'', passwordNueva:'', confirmacion:'' };
  cambioAbierto = false;
  expira = '';
  datos: Fila[] = [];
  referencias: Partial<Record<Modulo, Fila[]>> = {};
  consulta = '';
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
  detalle: Fila | null = null;
  idDetalle: number | null = null;
  reseteando: Fila | null = null;
  claveTemporal = '';
  confirmacion: { titulo: string; mensaje: string; accion: () => Promise<void> } | null = null;
  resumen = {cotizaciones: 0, clientes: 0, oportunidades: 0};
  recientes: Fila[] = [];

  get admin(): boolean { return this.sesion.perfil()?.rol === 'ADMINISTRADOR'; }
  get modulo(): Modulo { return this.vista === 'inicio' ? 'cotizaciones' : this.vista; }
  get editable(): boolean { return this.admin || !['servicios','productos','usuarios'].includes(this.vista); }
  get campos(): Campo[] {
    return CAMPOS[this.modulo].filter(c => this.modulo !== 'usuarios' ||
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
    this.sesion.perfil.set(null);
    this.sesion.aviso.set(aviso);
    this.datos = [];
    this.recientes = [];
    this.referencias = {};
    this.resumen = {cotizaciones:0, clientes:0, oportunidades:0};
    this.cerrarEdicion();
    this.cambio = { passwordActual:'', passwordNueva:'', confirmacion:'' };
    this.cambioAbierto = false;
  }

  navegar(vista: 'inicio' | Modulo) {
    return this.ejecutar(async () => {
      this.vista = vista;
      this.cambioAbierto = false;
      this.cerrarEdicion();
      this.consulta = '';
      this.filtro = '';
      this.desde = '';
      this.hasta = '';
      this.orden = 'id';
      this.direccion = 'desc';
      this.pagina = 0;
      this.datos = [];
      if (vista === 'inicio') await this.cargarInicio();
      else await this.cargarLista();
    });
  }

  private async cargarInicio() {
    const [cotizaciones, clientes, oportunidades] = await Promise.all([
      this.get<Pagina>('/api/cotizaciones/buscar?tamano=6&orden=id&direccion=desc'),
      this.get<Pagina>('/api/clientes/buscar?tamano=1'),
      this.get<Pagina>('/api/oportunidades/buscar?tamano=1')
    ]);
    this.resumen = {cotizaciones:cotizaciones.totalElementos, clientes:clientes.totalElementos,
      oportunidades:oportunidades.totalElementos};
    this.recientes = cotizaciones.contenido;
  }

  buscar() { this.pagina = 0; return this.ejecutar(() => this.cargarLista()); }

  paginar(delta: number) {
    return this.ejecutar(async () => {
      this.pagina = Math.max(0, this.pagina + delta);
      await this.cargarLista();
    });
  }

  private async cargarLista() {
    const modulo = this.modulo;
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
    if (this.filtro) params.set(modulo === 'cotizaciones' ? 'estado' : modulo === 'oportunidades' ? 'etapa' : 'activo', this.filtro);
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

  editar(fila?: Fila) {
    return this.ejecutar(async () => {
      const modulo = this.modulo;
      if (modulo === 'oportunidades') this.referencias.clientes = await this.get<Fila[]>('/api/clientes');
      if (modulo === 'cotizaciones') this.referencias.oportunidades = await this.get<Fila[]>('/api/oportunidades');
      this.editando = fila ?? null;
      this.reseteando = null;
      this.formulario = fila ? {...fila, clienteId:fila['cliente']?.id ?? null,
        oportunidadId:fila['oportunidad']?.id ?? null} : {
        activo:true, etapa:'NUEVA', canalOrigen:'OTRO', vigenciaDias:15, rol:'COMERCIAL',
        clienteId:null, oportunidadId:null
      };
    });
  }

  guardar() {
    return this.ejecutar(async () => {
      if (!this.formulario) return;
      const modulo = this.modulo;
      const f = this.formulario;
      const body: Fila = {};
      for (const campo of this.campos) {
        if (f[campo.key] !== undefined) body[campo.key] = f[campo.key];
      }
      if (modulo === 'oportunidades') {
        body['cliente'] = {id:f['clienteId']}; delete body['clienteId'];
      }
      if (modulo === 'cotizaciones') {
        body['oportunidad'] = {id:f['oportunidadId']}; delete body['oportunidadId'];
        if (!body['fechaEmision']) delete body['fechaEmision'];
      }
      const fila = await this.escribir<Fila>(this.editando ? 'PUT' : 'POST',
        '/api/' + modulo + (this.editando ? '/' + this.editando['id'] : ''), body);
      this.formulario = null;
      this.editando = null;
      this.mensaje = 'Registro guardado.';
      if (modulo === 'cotizaciones') await this.cargarCotizacion(fila['id']);
      await this.cargarLista();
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

  confirmar() {
    const accion = this.confirmacion?.accion;
    this.confirmacion = null;
    if (accion) return this.ejecutar(accion);
    return Promise.resolve();
  }

  restablecer(fila: Fila) {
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

  abrirCotizacion(fila: Fila) {
    return this.ejecutar(async () => {
      if (this.vista !== 'cotizaciones') { this.vista = 'cotizaciones'; await this.cargarLista(); }
      this.formulario = null;
      await this.cargarCotizacion(fila['id']);
    });
  }

  private async cargarCotizacion(id: number) {
    const cotizacion = await this.get<Fila>('/api/cotizaciones/' + id);
    this.detalles = await this.get<Fila[]>('/api/detalles-cotizacion/cotizacion/' + encodeURIComponent(cotizacion['codigo']));
    this.cotizacion = cotizacion;
    this.detalle = null;
    this.idDetalle = null;
  }

  editarDetalle(fila?: Fila) {
    return this.ejecutar(async () => {
      const [servicios, productos] = await Promise.all([this.get<Fila[]>('/api/servicios'), this.get<Fila[]>('/api/productos')]);
      this.referencias.servicios = servicios;
      this.referencias.productos = productos;
      this.idDetalle = fila?.['id'] ?? null;
      this.detalle = fila ? {tipo:fila['servicio'] ? 'servicios' : 'productos',
        conceptoId:fila['servicio']?.id ?? fila['producto']?.id, descripcion:fila['descripcion'],
        cantidad:fila['cantidad'], precioUnitario:fila['precioUnitario'],
        tipoDescuento:fila['tipoDescuento'], valorDescuento:fila['valorDescuento']} :
        {tipo:'servicios', conceptoId:null, descripcion:'', cantidad:1, precioUnitario:0, tipoDescuento:'NINGUNO', valorDescuento:0};
    });
  }

  opcionesConcepto(): Fila[] {
    if (!this.detalle) return [];
    return (this.referencias[this.detalle['tipo'] as Modulo] ?? [])
      .filter(f => f['activo'] || f['id'] === this.detalle?.['conceptoId']);
  }

  seleccionarConcepto(id: number | null) {
    if (!this.detalle) return;
    this.detalle['conceptoId'] = id;
    const f = this.opcionesConcepto().find(c => c['id'] === id);
    if (f) {
      this.detalle['descripcion'] = f['nombre'];
      this.detalle['precioUnitario'] = f['precioReferencial'];
    }
  }

  guardarDetalle() {
    return this.ejecutar(async () => {
      if (!this.detalle || !this.cotizacion) return;
      const d = this.detalle;
      const id = this.cotizacion['id'];
      const body = {
        cotizacion:{id}, [d['tipo'] === 'servicios' ? 'servicio' : 'producto']:{id:d['conceptoId']},
        descripcion:d['descripcion'], cantidad:d['cantidad'], precioUnitario:d['precioUnitario'],
        tipoDescuento:d['tipoDescuento'], valorDescuento:d['tipoDescuento'] === 'NINGUNO' ? 0 : d['valorDescuento']
      };
      await this.escribir(this.idDetalle ? 'PUT' : 'POST',
        '/api/detalles-cotizacion' + (this.idDetalle ? '/' + this.idDetalle : ''), body);
      await this.cargarCotizacion(id);
      await this.cargarLista();
      this.mensaje = 'Detalle guardado. Totales actualizados.';
    });
  }

  quitarDetalle(fila: Fila) {
    const id = this.cotizacion?.['id'];
    this.confirmacion = {titulo:'Eliminar detalle', mensaje:'¿Quieres quitar esta línea de la cotización?',
      accion:async () => {
        await this.escribir('DELETE', '/api/detalles-cotizacion/' + fila['id']);
        await this.cargarCotizacion(id);
        await this.cargarLista();
      }};
  }

  cambiarEstado(estado: string) {
    const id = this.cotizacion?.['id'];
    if (!id) return;
    this.confirmacion = {titulo:'Cambiar estado', mensaje:'La cotización pasará a ' + this.etiqueta(estado) + '.',
      accion:async () => {
        await this.escribir('PATCH','/api/cotizaciones/' + id + '/estado',estado);
        await this.cargarCotizacion(id);
        await this.cargarLista();
        this.mensaje = 'Estado actualizado.';
      }};
  }

  descargar(fila: Fila) {
    return this.ejecutar(async () => {
      const codigo = fila['codigo'];
      const blob = await firstValueFrom(this.http.get('/api/cotizaciones/' + encodeURIComponent(codigo) + '/pdf', {responseType:'blob'}));
      const url = URL.createObjectURL(blob);
      const enlace = document.createElement('a');
      enlace.href = url;
      enlace.download = codigo + '.pdf';
      enlace.click();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
    });
  }

  nombre(fila: Fila) {
    return fila['razonSocial'] ?? fila['titulo'] ?? fila['codigo'] ?? fila['nombre'] ?? fila['nombreCompleto'] ?? '';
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
    this.reseteando = null;
    this.claveTemporal = '';
    this.confirmacion = null;
  }

  private get<T>(url: string) { return firstValueFrom(this.http.get<T>(url)); }

  private csrf() { return this.get('/api/auth/csrf'); }

  private async escribir<T = unknown>(method: string, url: string, body?: unknown): Promise<T> {
    await this.csrf();
    return firstValueFrom(this.http.request<T>(method, url, typeof body === 'string'
      ? {body:JSON.stringify(body),headers:{'Content-Type':'application/json'}}
      : {body}));
  }

  private async ejecutar(accion: () => Promise<void>) {
    if (this.ocupado) return;
    this.ocupado = true;
    this.error = '';
    this.mensaje = '';
    try { await accion(); }
    catch (e) {
      this.error = this.errorDe(e);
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

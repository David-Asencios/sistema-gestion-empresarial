export type Modulo = 'clientes' | 'oportunidades' | 'cotizaciones' | 'servicios' | 'productos' | 'usuarios';
export type Campo = { key: string; label: string; type?: 'number' | 'email' | 'date' | 'select' | 'textarea' | 'checkbox' | 'password';
  required?: boolean; options?: string[]; min?: number; step?: string; max?: number; fuente?: 'clientes' | 'oportunidades' };
export const TITULOS: Record<Modulo, string> = {
  clientes: 'Clientes', oportunidades: 'Oportunidades', cotizaciones: 'Cotizaciones',
  servicios: 'Servicios', productos: 'Productos', usuarios: 'Usuarios'
};
export const ETAPAS = ['NUEVA', 'EN_NEGOCIACION', 'GANADA', 'PERDIDA'];
export const CANALES = ['REFERIDO', 'LLAMADA', 'WHATSAPP', 'FACEBOOK_MARKETPLACE', 'PAGINA_WEB', 'OTRO'];
export const ESTADOS = ['BORRADOR', 'ENVIADA', 'ACEPTADA', 'RECHAZADA', 'VENCIDA'];

const catalogo: Campo[] = [
  {key:'nombre',label:'Nombre',required:true,max:150},
  {key:'descripcion',label:'Descripción',type:'textarea'},
  {key:'precioReferencial',label:'Precio referencial (S/)',type:'number',required:true,min:0,step:'0.01'},
  {key:'activo',label:'Activo',type:'checkbox'}
];

export const CAMPOS: Record<Modulo, Campo[]> = {
  clientes: [
    {key:'razonSocial',label:'Razón social',required:true,max:100},
    {key:'ruc',label:'RUC',max:11},
    {key:'nombreContacto',label:'Contacto',required:true,max:100},
    {key:'telefono',label:'Teléfono',max:9},
    {key:'correo',label:'Correo',type:'email',max:100},
    {key:'direccion',label:'Dirección',max:250},
    {key:'activo',label:'Activo',type:'checkbox'}
  ],
  oportunidades: [
    {key:'titulo',label:'Título',required:true,max:150},
    {key:'clienteId',label:'Cliente',type:'select',fuente:'clientes',required:true},
    {key:'etapa',label:'Etapa',type:'select',options:ETAPAS,required:true},
    {key:'canalOrigen',label:'Canal de origen',type:'select',options:CANALES,required:true},
    {key:'descripcion',label:'Descripción',type:'textarea'},
    {key:'observaciones',label:'Observaciones',type:'textarea'}
  ],
  cotizaciones: [
    {key:'oportunidadId',label:'Oportunidad',type:'select',fuente:'oportunidades',required:true},
    {key:'fechaEmision',label:'Fecha de emisión',type:'date'},
    {key:'vigenciaDias',label:'Vigencia (días)',type:'number',required:true,min:1,step:'1'},
    {key:'alcanceServicio',label:'Alcance y consideraciones',type:'textarea'}
  ],
  servicios: catalogo,
  productos: catalogo,
  usuarios: [
    {key:'username',label:'Usuario',required:true,max:50},
    {key:'nombreCompleto',label:'Nombre completo',required:true,max:100},
    {key:'rol',label:'Rol',type:'select',options:['COMERCIAL','ADMINISTRADOR'],required:true},
    {key:'claveTemporal',label:'Contraseña temporal',type:'password',required:true,max:128},
    {key:'activo',label:'Cuenta activa',type:'checkbox'}
  ]
};

export type Modulo = 'clientes' | 'cotizaciones' | 'servicios' | 'productos' | 'usuarios' | 'plantillas-alcance';
export type Campo = { key: string; label: string; type?: 'number' | 'email' | 'date' | 'select' | 'textarea' | 'checkbox' | 'password';
  required?: boolean; options?: string[]; min?: number; step?: string; max?: number; pattern?: string; fuente?: 'clientes' };
export const TITULOS: Record<Modulo, string> = {
  clientes: 'Clientes', cotizaciones: 'Cotizaciones',
  servicios: 'Servicios', productos: 'Productos', usuarios: 'Usuarios', 'plantillas-alcance': 'Plantillas de alcances'
};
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
    {key:'ruc',label:'RUC',max:11,pattern:'[0-9]{11}'},
    {key:'nombreContacto',label:'Contacto principal de la ficha',required:true,max:100},
    {key:'telefono',label:'Teléfono',max:9},
    {key:'correo',label:'Correo',type:'email',max:100},
    {key:'direccion',label:'Dirección principal de la ficha',max:250},
    {key:'activo',label:'Activo',type:'checkbox'}
  ],
  cotizaciones: [
    {key:'clienteId',label:'Cliente',type:'select',fuente:'clientes',required:true},
    {key:'asunto',label:'Asunto (opcional)',max:150},
    {key:'fechaEmision',label:'Fecha de emisión',type:'date'},
    {key:'vigenciaDias',label:'Vigencia (días)',type:'number',required:true,min:1,step:'1'},
    {key:'alcanceServicio',label:'Alcance y consideraciones',type:'textarea'}
  ],
  servicios: [...catalogo, {key:'tipo',label:'Tipo de servicio',type:'select',options:['SERVICIO','ALQUILER'],required:true}],
  productos: catalogo,
  'plantillas-alcance': [
    {key:'nombre',label:'Nombre',required:true,max:150},
    {key:'texto',label:'Alcances y consideraciones',type:'textarea',required:true,max:4000}
  ],
  usuarios: [
    {key:'username',label:'Usuario',required:true,max:50},
    {key:'nombreCompleto',label:'Nombre completo',required:true,max:100},
    {key:'rol',label:'Rol',type:'select',options:['COMERCIAL','ADMINISTRADOR'],required:true},
    {key:'claveTemporal',label:'Contraseña temporal',type:'password',required:true,max:128},
    {key:'activo',label:'Cuenta activa',type:'checkbox'}
  ]
};

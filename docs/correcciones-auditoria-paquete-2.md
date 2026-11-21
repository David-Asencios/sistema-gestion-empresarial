# Auditoría: segundo paquete de correcciones

Se atienden AUD-05, AUD-06, AUD-07 y AUD-08 mediante validaciones de la aplicación. Se conserva el esquema de MySQL y el funcionamiento de cotizaciones emitidas, PDFs, seguimiento y alquileres.

## Textos

| Campo | Límite aplicado |
|---|---|
| Alcances de cotización | 50000 caracteres de texto y 60000 bytes UTF-8 almacenados |
| Plantilla de alcances | 4000 caracteres de texto y 60000 bytes UTF-8 almacenados |
| Descripción de servicio/producto | 60000 bytes UTF-8; entrada HTTP limitada además a 60000 caracteres |

El límite de almacenamiento se comprueba tanto para texto plano como para HTML enriquecido limpio. Una letra con tilde y algunos símbolos ocupan más de un byte. Un exceso devuelve 400 y no se recorta silenciosamente.

Se conservan las líneas en blanco y el formato permitido. Las comprobaciones previas sobre la base operativa encontraron cero descripciones/alcances superiores a 60000 bytes y cero RUC no vacíos con formato irregular. No se modificaron registros existentes.

## Plantillas

El controlador delega en PlantillaAlcanceService. Los DTO se ubican en PlantillaAlcanceDTO; las rutas y los campos JSON se mantienen.

El servicio comprueba que los servicios y productos asociados existan. Una asociación inexistente devuelve 400 al crear o actualizar, sin guardar parcialmente la plantilla.

Si un catálogo está relacionado con una plantilla, su eliminación devuelve 409 con un mensaje que permite comprender la dependencia. Se puede desactivar el concepto o quitar la asociación antes de eliminarlo. Las restricciones ya existentes para conceptos usados en cotizaciones siguen aplicándose.

La comprobación y guardado bloquean las filas de catálogo en un orden estable: servicios por ID y después productos por ID. El borrado del catálogo usa el mismo bloqueo para evitar intercalarse entre la comprobación y el guardado de la plantilla.

Las claves foráneas adicionales de las tablas puente quedan para las migraciones aprobadas en una fase posterior. Estas validaciones protegen las operaciones de esta aplicación; no sustituyen todavía las restricciones físicas ante escrituras externas a la API.

## Conceptos inactivos

- No se puede añadir una línea nueva con un servicio o producto inactivo.
- Una línea existente puede conservar su referencia aunque el concepto se desactive después.
- No se puede cambiar la línea a otro concepto inactivo ni trasladarla a otra cotización usando un concepto inactivo.
- Las cotizaciones emitidas mantienen sus reglas de inmutabilidad.

El backend aplica estas reglas aunque alguien llame directamente a la API.

## RUC

El RUC continúa siendo opcional. Cuando se informa, debe contener 11 dígitos; la API elimina espacios exteriores y convierte valores en blanco en ausencia.

La ficha de clientes y el alta rápida muestran un aviso y bloquean el guardado ante un formato inválido. No se agregó consulta ni comprobación contra SUNAT.

## Verificación ejecutada

- 21 pruebas nuevas: límites de bytes con caracteres ASCII, tildes, símbolos y emoji; HTML limpio; RUC; asociaciones; conceptos inactivos; rechazo de actualizaciones sin sobrescribir los datos persistidos.
- Suite completa: 238 casos contabilizados, 237 ejecutados sin fallos y Newman omitido. Incluye los 2 controles MySQL con cuenta SELECT sobre la base restaurada.
- Angular compila; permanece el aviso conocido de quill-delta CommonJS.
- Chrome temporal con API simulada: RUC inválido, válido y opcional en ficha; validación en alta rápida; creación de cliente con contactos/direcciones; cancelación; reintento sin duplicar y conservación de la cotización normal/PDF.
- Las pruebas de escritura utilizaron H2. No se aplicó ninguna migración ni se inició el backend operativo para realizar cambios de esquema.

## Compatibilidad y reversión

La respuesta 409 al intentar borrar un concepto asociado a una plantilla es un cambio de comportamiento deliberado. Las asociaciones inexistentes y las entradas inválidas pasan a rechazarse con 400. El resto de campos JSON y rutas no cambia.

La corrección se guarda en un commit separado del primer paquete. Su reversión no necesita restaurar la base, porque no hay migración ni modificación de datos operativos. El commit b5c535a conserva el primer paquete.

Continúan pendientes el control de versiones de formularios, las migraciones con restricciones físicas y el tratamiento de los dos documentos históricos. La reorganización amplia del frontend no forma parte de este paquete.

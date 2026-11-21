# Revisión de dependencias y avisos de seguridad

Revisión del 21 de noviembre de 2026, sobre la copia independiente. Alcance: árbol Maven resuelto, coincidencias OSV por paquete y versión, auditoría npm completa y de producción, revisión de aplicabilidad y pruebas de compatibilidad. No equivale a una certificación de seguridad.

## Resultado

| Control | Antes | Después |
|---|---|---|
| npm audit completo | 16 paquetes con avisos moderados | 0 avisos |
| npm audit --omit=dev | 0 avisos | 0 avisos |
| OSV: 143 paquetes Maven resueltos, incluidos los de prueba | 2 coincidencias, ambas en jsoup 1.22.1 | 0 coincidencias |

Los 16 paquetes npm afectados no representaban 16 vulnerabilidades independientes: propagaban principalmente los avisos de glob y minimatch por la cadena de Angular CLI. Se encontraban en herramientas de desarrollo. Los dos avisos Java correspondían a condiciones específicas; no se demostró explotación en este sistema.

## Cambios acotados

- jsoup pasa de 1.22.1 a **1.23.2**, versión que incluye las correcciones identificadas. Se eligió esta revisión para reducir el alcance de cambios del parser, sin saltar a 1.24.
- glob pasa de 13.0.7 a **14.0.6** y minimatch de 10.2.6 a **11.0.8**, con overrides limitados a los rangos afectados.
- El lockfile actualiza además path-scurry a 3.0.0 e incorpora @isaacs/nonrecursive-glob-match 1.1.0 como dependencias transitivas.
- Las versiones resueltas de Angular CLI, Angular y las dependencias de producción del frontend se conservan. No se ejecutó npm audit fix --force.
- No cambian código funcional, diseño, contratos, esquema ni registros comerciales.

Los overrides son actualizaciones mayores de bibliotecas transitivas, no de Angular. Sus cambios incluyen la representación interna del matching y algunos casos límite de patrones. Por ello se comprobaron instalación limpia, compilación, generación Angular en dry-run y funcionamiento de la interfaz. Estos controles no cubren todos los comandos posibles de Angular CLI.

Revisar los overrides cuando el árbol oficial de Angular ya incorpore versiones corregidas. No retirarlos sin repetir audit y las comprobaciones de compatibilidad. Node 24.18.0 y npm 11.16.0 fueron las herramientas usadas; satisfacen los requisitos de las bibliotecas actualizadas.

## Aplicabilidad revisada

**jsoup, GHSA-pmhh-3w7g-xqp8 / CVE-2026-71497:** afecta a la limpieza con listas personalizadas que permitan determinados elementos raw-text. TextoEnriquecido usa una lista personalizada de párrafos, formato y listas; no permite script, style, textarea ni esos elementos especiales. Los atributos CSS pasan además por una lista cerrada de colores. No se interpretó la coincidencia de versión como demostración de XSS en la aplicación.

**jsoup, GHSA-65r4-943x-97jj / CVE-2026-75140:** describe consumo de memoria del parser XML por espacios de nombres anidados. La ruta revisada usa parseBodyFragment para HTML, no XmlTreeBuilder. Las notas de 1.23.2 incluyen la mejora de seguimiento de namespaces del cambio #2556. OSV identifica 1.23.2 como corregida; el texto narrativo de ese aviso contiene una formulación ambigua sobre el límite, por lo que se contrastó con las notas del fabricante y se repitió la consulta de la versión exacta.

**glob, GHSA-3g3m-2fjr-6pw4:** cancelación que podía permitir continuar el recorrido del sistema de archivos. Versión corregida desde 14.0.2.

**minimatch, GHSA-g3hv-75wg-m249:** amplificación de patrones bajo ciertas opciones de optimización. Versión corregida desde 11.0.1.

Las correcciones se aplicaron aunque no se haya demostrado una ruta explotable en este sistema. No se cambiaron indiscriminadamente Spring Boot, PDFBox ni otras bibliotecas sin un hallazgo que justificara ese cambio.

## Validación realizada

- Inventario Maven de 143 paquetes, consulta de versiones exactas a OSV y descarga de sus dos avisos para revisar condiciones y correcciones. La respuesta no requirió paginación; no se interpretó un error de red como resultado limpio.
- npm ci en una carpeta de ensayo independiente, usando el lockfile corregido; auditoría completa y producción con cero avisos.
- Build de producción de Angular correcto; conserva el aviso de optimización CommonJS de quill-delta, que no es una vulnerabilidad identificada.
- Generación de componente mediante Angular CLI en dry-run correcta, sin crear archivos.
- Chrome sin ventana sobre el build nuevo y una API simulada: conflicto de cliente/cotización, consulta de datos actuales, conservación del formulario, rechazo del reintento antiguo y reapertura con versión vigente.
- Maven verify correcto: 264 pruebas contabilizadas, 263 ejecutadas sin fallos ni errores y una comprobación opcional de Postman omitida. Incluye permisos, sesiones, consultas por lote, conflictos de edición, integridad referencial MySQL, saneamiento del HTML y PDF con negrita, colores, listas y espacios en blanco.

Los ensayos no escribieron datos de prueba en la base operativa. Los informes completos y logs se conservan fuera del repositorio; no contienen volcados comerciales.

## Repetir los controles

Desde frontend:

```powershell
npm.cmd ci
npm.cmd audit
npm.cmd audit --omit=dev
npm.cmd run build
npm.cmd exec -- ng generate component prueba-dependencias --dry-run --skip-tests
```

Desde backend:

```powershell
.\mvnw.cmd dependency:tree -DoutputType=json -DoutputFile=target/dependencias.json
.\mvnw.cmd verify
```

Para repetir el contraste Java, enviar a la API OSV una consulta por cada coordenada Maven pública (groupId:artifactId) y su versión exacta del inventario, usando POST /v1/querybatch. Revisar los avisos completos de cada coincidencia, ámbitos y condiciones; no subir código, credenciales ni datos del negocio. Gestionar next_page_token cuando aparezca. La suite MySQL opcional necesita las cuentas y bases desechables documentadas en los paquetes anteriores.

## Límites y pendientes

Un resultado cero indica ausencia de coincidencias en las fuentes consultadas en esa fecha. No cubre vulnerabilidades desconocidas, todas las fuentes posibles, plugins Maven y sus dependencias, el JDK, Node/npm globales, el servidor MySQL ni el sistema operativo. Tampoco sustituye una revisión de lógica de negocio o una prueba de penetración.

Este paquete atiende los avisos de dependencias identificados y añade el contraste transitivo Java con OSV. Siguen pendientes la automatización continua, ampliar las pruebas de interfaz, consolidar la documentación y separar la configuración para un despliegue público. El sistema local no se considera listo para publicarse únicamente por este resultado.

Actualización posterior: las comprobaciones de GitHub Actions y el control OSV reutilizable ya se prepararon y validaron localmente; falta conectarlas al remoto y verificar su primera ejecución. Véase [integración continua](integracion-continua.md). Los demás pendientes anteriores continúan abiertos.

## Fuentes

- [Aviso del mantenedor de jsoup sobre Cleaner](https://github.com/jhy/jsoup/security/advisories/GHSA-pmhh-3w7g-xqp8).
- [jsoup 1.23.2: notas del fabricante y mejora del parser XML](https://github.com/jhy/jsoup/releases/tag/jsoup-1.23.2).
- [Aviso de consumo de memoria XML en OSV](https://osv.dev/vulnerability/GHSA-65r4-943x-97jj).
- [Aviso del mantenedor de glob](https://github.com/isaacs/node-glob/security/advisories/GHSA-3g3m-2fjr-6pw4).
- [Aviso del mantenedor de minimatch](https://github.com/isaacs/minimatch/security/advisories/GHSA-g3hv-75wg-m249).
- [Cambios de glob 14](https://github.com/isaacs/node-glob/blob/main/changelog.md).
- [API oficial de OSV: querybatch y paginación](https://google.github.io/osv.dev/post-v1-querybatch/).

## Activación operativa

Completada el 21 de noviembre de 2026:

- Se incorporó el código probado e648066 a codex/auditoria-correcciones por avance directo.
- Antes de modificar los artefactos se creó un respaldo completo actualizado, se restauró en una base independiente y se comprobaron sus 20 tablas por SHA-256. Se guardaron el JAR y los manifiestos npm anteriores.
- Se detuvieron únicamente los procesos identificados del backend y frontend de esta copia.
- Se instaló el JAR generado por la suite completa, comprobando su SHA-256 y la presencia de jsoup-1.23.2.jar.
- npm ci instaló el lockfile corregido en la carpeta propia del frontend; npm audit sobre la instalación operativa informó cero avisos.
- Los dos servicios volvieron a arrancar. Interfaz, CSRF directo y proxy API respondieron 200; la API privada sin sesión devolvió 401.
- Los datos de las 20 tablas preexistentes se conservaron antes del arranque y los de las 18 tablas comerciales e históricas coincidieron con el respaldo restaurado después del arranque. Las dos tablas de sesión se excluyeron solo de esta segunda comparación por su actividad normal.
- No se aplicaron migraciones nuevas: el esquema sigue en V3. No se añadieron registros comerciales de prueba ni se hizo push.

Los respaldos y las evidencias permanecen fuera del repositorio, en el perfil local del usuario. Los avisos de npm sobre paquetes con scripts de instalación pendientes de aprobación no impidieron instalar, compilar ni arrancar en el entorno comprobado; no se habilitaron globalmente scripts adicionales para silenciarlos.

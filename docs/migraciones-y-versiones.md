# Migraciones y control de versiones de formularios

**Estado: activado en la copia independiente, después de la autorización del usuario.**

## Qué cambia para el usuario

Clientes, cabeceras de cotización, propuestas con PDF adjunto y comentarios internos llevan una versión técnica invisible en sus respuestas.

Al guardar, la API compara la versión del formulario con la guardada. Si cambió, devuelve 409 con código VERSION_DESACTUALIZADA. Angular conserva lo escrito y ofrece **Ver datos actuales**, una consulta que no reemplaza el formulario ni renueva automáticamente su versión. Para realizar una nueva edición, se vuelve a abrir el registro, se revisa lo guardado y se aplican los cambios deseados.

Al volver a editar desde un listado, Angular consulta el registro por ID; no reutiliza una copia antigua del listado. Consultar el registro o reintentar una versión antigua no permite saltarse la comprobación.

La protección cubre la ficha y opciones adicionales del cliente, la cabecera y resumen PDF de la cotización y el comentario interno. Las acciones de estado y los detalles conservan sus bloqueos y reglas existentes. Este paquete no añade una versión independiente a cada línea, catálogo o equipo.

## Contratos API

- POST de cliente/cotización: no requiere version. Si se aporta, el servidor no la usa para inicializar la entidad.
- GET y respuestas de cliente/cotización: incluyen version.
- PUT /api/clientes/{id}: requiere version en el JSON.
- PUT /api/cotizaciones/{id}: requiere version en el JSON.
- PUT /api/cotizaciones/{id}/pdf-adjunto: requiere cotizacion.version dentro de la parte datos.
- PATCH /api/cotizaciones/{id}/comentario-interno: requiere version junto a comentarioInterno.
- Versión omitida o negativa: 400. Versión antigua: 409. No se guarda parcialmente la edición rechazada.
- Los consumidores deben leer y conservar la versión al abrir el formulario. No deben obtener una versión nueva automáticamente solo para forzar un reintento.
- El valor es opaco para el consumidor: no se debe calcular version + 1 en el navegador. Se utiliza el valor devuelto por la API.

Las pruebas antiguas usan un auxiliar explícito que simula abrir el formulario antes de actualizar. Las pruebas de conflicto envían versiones antiguas deliberadamente, sin ese auxiliar.

## Migraciones incluidas

Flyway 12.4.0 está gestionado por Spring Boot 4.1.2. Se usan spring-boot-starter-flyway y flyway-mysql. No se actualizaron el resto de dependencias.

### V1__esquema_inicial.sql

Crea el esquema para una **base vacía**, incluidas sesiones y tablas históricas conservadas. No contiene clientes, usuarios, contraseñas, propuestas ni PDFs. No incluye DROP TABLE ni CREATE DATABASE. No copia los contadores AUTO_INCREMENT de los registros existentes.

Se conservan las tablas históricas de órdenes sin reactivar el módulo. El esquema de sesión se crea en la misma línea base, en vez de crearlo en cada arranque.

### V2__version_clientes_cotizaciones.sql

Cambio de tablas comerciales que se aplicaría a una instalación existente:

```sql
ALTER TABLE clientes ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE cotizaciones ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
```

Los registros existentes comienzan con versión 0. No se recalculan importes ni se modifican códigos, textos o PDFs.

Flyway añade además su tabla flyway_schema_history para registrar línea base y migraciones con su checksum. Las FK de asociaciones de plantillas se incorporaron posteriormente mediante V3; consulta [integridad de plantillas](integridad-plantillas.md).

## Configuración

- Hibernate pasa de update a validate.
- Flyway baseline-on-migrate permanece false: una base con tablas y sin historial exige una línea base explícita.
- clean-disabled permanece true.
- La creación JDBC de tablas de sesión pasa a never: las crea V1 en instalaciones nuevas.
- APP_DB_NAME permite elegir la base, manteniendo sistema_gestion_comercial_app como valor predeterminado. El script de arranque carga esa variable del .env.
- El perfil H2 test y el perfil mysql-verify desactivan Flyway. El de verificación mantiene cuentas SELECT y exclusión de inicializadores y limpieza de sesiones.

En otras instalaciones existentes, completar la línea base y V2 antes de activar este código. La copia independiente de este proyecto ya fue migrada.

## Procedimiento propuesto para la instalación existente

Este procedimiento se ejecutó una vez sobre la copia independiente después de la autorización. En bases que ya tienen historial Flyway no se repite baseline.

1. Acordar una ventana breve sin escrituras. Detener el backend y evitar el uso de pestañas antiguas.
2. Crear un respaldo actualizado completo, incluidos los BLOB de PDFs, y comprobar su restauración.
3. Comparar el esquema real con V1, comprobar que no hay columnas version ni historial Flyway previos y confirmar el destino. No registrar una línea base por el mero hecho de que una base no esté vacía.
4. Desde backend de esta rama, configurar MIGRATION_DB_URL, MIGRATION_DB_USERNAME y MIGRATION_DB_PASSWORD con una cuenta autorizada para migrar y el destino explícito. Mantener la contraseña fuera del repositorio.
5. Consultar el destino con flyway:info. Registrar V1 con flyway:baseline y después aplicar V2 con flyway:migrate. Comprobar el resultado de cada comando antes de continuar.
6. Ejecutar flyway:validate. Comprobar que solo se añadió el historial y las dos columnas, que las versiones iniciales son 0 y que los datos y documentos originales coinciden con el respaldo.
7. Incorporar el commit probado a la copia operativa y ejecutar el backend y Angular compatibles. Hibernate debe validar el esquema; no debe reconstruirlo.
8. Abrir una nueva sesión y recargar el navegador. Verificar lectura, permisos y un guardado controlado antes de reanudar el uso normal.

Ejemplo de comandos, con el destino y la cuenta definidos explícitamente por el operador:

```powershell
# Desde backend. Preparar las tres variables MIGRATION_DB_* sin guardar secretos.
.\mvnw.cmd flyway:info
if ($LASTEXITCODE -ne 0) { throw 'Revisar destino' }
.\mvnw.cmd flyway:baseline
if ($LASTEXITCODE -ne 0) { throw 'No continuar' }
.\mvnw.cmd flyway:migrate
if ($LASTEXITCODE -ne 0) { throw 'Revisar la migración' }
.\mvnw.cmd flyway:validate
```

No activar baselineOnMigrate=true, no ejecutar clean y no modificar el contenido de una migración ya aplicada. Una diferencia posterior se resuelve con una nueva migración, no borrando el historial ni usando repair sin análisis.

## Ensayos ejecutados el 21 de noviembre de 2026

- Base restaurada sin historial: migrate rechazado por falta de línea base explícita.
- Base restaurada: baseline V1 y migración V2 completadas; segunda ejecución sin cambios pendientes.
- Base vacía: V1 y V2 completadas, sin importar registros comerciales ni usuarios del origen.
- Comparación de las 20 tablas restauradas: todas las columnas originales y los PDFs permanecen idénticos; solo se añadieron las columnas técnicas y el historial.
- Casos de versión, incluido guardado simultáneo: 5 pruebas en H2 y repetición de las 5 en MySQL de ensayo, sin fallos.
- Suite completa y empaquetado: 243 casos contabilizados, 242 ejecutados sin fallos y Newman omitido. Incluye la comprobación SELECT del clon MySQL migrado.
- Angular compila. Chrome con API simulada verifica el conflicto de cliente y cotización, consulta de datos actuales, conservación del formulario, rechazo de reintento antiguo y reapertura con versión vigente.
- JAR empaquetado iniciado sobre la base de ensayo: Flyway e Hibernate validan; CSRF devuelve 200 y la API privada sin sesión devuelve 401. El proceso temporal se detuvo después de la comprobación.

Al cerrar los ensayos, la copia operativa permanecía en b0d9829. La activación posterior se realizó únicamente después de la autorización expresa y se registra a continuación.

## Activación operativa autorizada

La activación se completó el 21 de noviembre de 2026:

- Respaldo completo actualizado restaurado en una base separada; CHECKSUM coincidente en las 20 tablas, incluidos los PDFs. También se conservó un JAR del código anterior b0d9829 fuera del repositorio.
- Esquema contrastado con el clon ensayado antes de registrar la línea base.
- Flyway registró V1 como BASELINE y aplicó V2. No ejecutó el SQL de creación V1 sobre las tablas existentes.
- Todas las columnas originales de las 20 tablas se compararon por hashes después de la migración y conservaron exactamente sus datos. Las versiones técnicas comenzaron en 0.
- El código probado 198d4ef se incorporó por avance directo a codex/auditoria-correcciones. No se hizo push.
- Backend reconstruido y arrancado sobre la base independiente: Flyway validó el historial e Hibernate validó el esquema.
- Backend, interfaz y proxy API respondieron 200; la API privada sin sesión respondió 401. Se comprobó que el frontend sirve el nuevo código de conflictos.
- Después del arranque se verificó de nuevo la integridad de las 18 tablas comerciales e históricas, incluidos PDFs y correlativo. Las dos tablas de sesión se excluyen de esta segunda comparación porque su actividad normal puede actualizarse o caducar.

Los respaldos y logs están en el perfil local del usuario, fuera del repositorio. No se añadieron registros comerciales de prueba a la base operativa.

Al usar el sistema después de la actualización, recargar la pestaña con Ctrl+F5 para abrir formularios compatibles con el nuevo contrato de versión.
## Riesgos y reversión

MySQL hace commit implícito de ALTER TABLE. Si una sentencia falla, la anterior puede haber quedado aplicada: no se promete una reversión transaccional del conjunto.

Antes de activar, conservar el código/build anterior b0d9829 y el respaldo verificado. Ante un problema, detener escrituras y revisar el estado concreto. Las columnas aditivas pueden permanecer al volver temporalmente al build anterior; no se borran registros ni historial automáticamente.

Si se necesita restaurar un respaldo, reconciliar cualquier operación posterior para no perderla. Una vuelta al código antiguo pierde la protección de versiones; antes de reactivar el código nuevo se deben renovar las sesiones/formularios, manteniendo a todos los clientes en la versión de aplicación compatible.

La recuperación de los dos documentos antiguos sin original y los demás hallazgos pendientes no se consideran resueltos por esta migración.

## Referencias

[Configuración baselineOnMigrate de Flyway](https://documentation.red-gate.com/fd/flyway-baseline-on-migrate-setting-277578974.html): se conserva la barrera que exige una línea base explícita en esquemas existentes.

La definición de V1 corresponde al esquema real inspeccionado; no es un modelo idealizado ni una instrucción para reemplazar tablas que ya contienen datos.

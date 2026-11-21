# Integridad de las asociaciones de plantillas

Estado: activado en la copia independiente con autorización expresa del usuario el 21 de noviembre de 2026. La base operativa está en V3. El código probado e779225 se incorporó a codex/auditoria-correcciones.

## Propósito y comportamiento

La aplicación ya comprueba las asociaciones al guardar una plantilla y evita eliminar un concepto utilizado. V3 añade la misma protección en MySQL para impedir referencias inválidas cuando una escritura no pasa por esos servicios.

- Una plantilla solo puede asociarse a un servicio o producto existente.
- Un concepto asociado puede desactivarse; su asociación se conserva.
- Para eliminarlo primero se retira explícitamente su asociación, y se siguen cumpliendo las demás reglas comerciales.
- No se borran plantillas ni asociaciones automáticamente al eliminar un catálogo: no hay cascada desde servicios o productos.
- El diseño del frontend y los pasos de uso pueden cambiar. Estas reglas de integridad no fijan pantallas, botones ni distribución visual.

## Migración V3

Archivo: `backend/src/main/resources/db/migration/V3__integridad_catalogos_plantillas.sql`.

Añade los índices `idx_plantilla_servicio_catalogo` y `idx_plantilla_producto_catalogo`, y las claves foráneas `fk_plantilla_servicio_catalogo` y `fk_plantilla_producto_catalogo`. Las dos usan `ON UPDATE RESTRICT ON DELETE RESTRICT`.

No cambia columnas, importes, documentos, códigos ni numeración. V1 y V2 conservan sus archivos y checksums.

Antes de aplicar se deben comprobar las asociaciones huérfanas:

```sql
SELECT p.plantilla_id, p.servicio_id
FROM plantilla_alcance_servicios p
LEFT JOIN servicios s ON s.id = p.servicio_id
WHERE s.id IS NULL;

SELECT p.plantilla_id, p.producto_id
FROM plantilla_alcance_productos p
LEFT JOIN productos s ON s.id = p.producto_id
WHERE s.id IS NULL;
```

Ambas consultas deben quedar vacías. Si hay registros, detener el despliegue y revisar su significado; no eliminarlos automáticamente ni desactivar las comprobaciones de integridad.

## Ensayo y preservación

Se creó un respaldo completo privado, se restauró en una base independiente y se aplicó V3 allí. También se creó una base vacía y se ejecutaron V1, V2 y V3.

Se compararon exportaciones de las filas de las 20 tablas preexistentes, ordenadas por su clave primaria e incluyendo los binarios en hexadecimal, antes y después de V3 en la misma copia aislada. Su SHA-256 coincide. Se excluyó únicamente `flyway_schema_history`, que debe registrar la nueva migración.

Repetir migrate no aplicó nuevos cambios y validate pasó. Las pruebas de escritura usan una segunda base desechable, cuentas con SELECT/INSERT/UPDATE/DELETE y rollback por caso; las cuentas temporales se retiraron al terminar. Las pruebas de esquema usan una cuenta separada con SELECT.

La ejecución completa de Maven verify terminó con BUILD SUCCESS: 254 pruebas contabilizadas, 253 ejecutadas sin fallos ni errores y una comprobación opcional de Postman omitida. Incluye las 11 pruebas nuevas sobre MySQL y las dos de lectura y validación del esquema real. Se generó el JAR; no se sustituyó el que está ejecutando la instalación operativa.

Los respaldos y las evidencias con datos empresariales están fuera del repositorio. No se publican volcados, credenciales ni PDF de clientes.

## Ejecutar las pruebas de integridad

`IntegridadPlantillasMySqlTests` no arranca Spring ni ejecuta DDL. Exige una base MySQL ya migrada y cuyo nombre cumpla `sistema_gestion_comercial_integridad_[0-9_]+`; rechaza el nombre operativo antes de conectar.

Variables necesarias:

- INTEGRIDAD_MYSQL_TEST=true
- INTEGRIDAD_MYSQL_URL: URL JDBC de la base desechable migrada.
- INTEGRIDAD_MYSQL_USERNAME y INTEGRIDAD_MYSQL_PASSWORD: cuenta limitada a esa base.

Desde backend: `.\mvnw.cmd -Dtest=IntegridadPlantillasMySqlTests test`. Sin la variable de habilitación se omiten estas pruebas. No dirigirlas a una base con trabajo real.

Son 11 casos: altas y cambios de asociación inválidos, eliminación y cambio de ID de conceptos referenciados, desactivación permitida, retirada explícita de asociación y comprobación de las dos restricciones y sus índices. Los rechazos se verifican mediante SQLState 23000 y los códigos MySQL 1216/1452 o 1217/1451; la comprobación de metadatos identifica las restricciones exactas.

## Activación y recuperación

Antes de activar: detener únicamente el backend de esta instalación, crear un respaldo actualizado y comprobar otra vez las asociaciones. No reutilizar el respaldo de ensayo si hubo trabajo posterior. Revisar las dos tablas y los índices existentes, incorporar esta rama y arrancar el backend con Flyway habilitado. Verificar V3 exitosa, las dos FK y el funcionamiento habitual de plantillas y catálogos.

MySQL hace commit implícito de estos ALTER TABLE; las dos sentencias no forman una transacción atómica. En tablas grandes pueden requerir tiempo y bloqueos. Si falla la segunda, detener la activación e inspeccionar el esquema y el historial; no reintentar ciegamente, editar una migración aplicada ni ejecutar repair sin evaluar la causa.

La recuperación debe planificarse con el respaldo reciente, el artefacto anterior y el estado real de Flyway. Volver al JAR anterior no deshace la migración. Si se requiere revertir el esquema, usar un procedimiento revisado para retirar específicamente estas dos FK e índices y reconciliar el historial, o restaurar en una base separada antes de cambiar la conexión. No borrar registros para forzar la actualización.

La activación descrita a continuación aplicó este paquete a la base operativa. El frontend no requirió modificaciones.

## Activación operativa completada

- Se detuvo solo el backend identificado de la instalación independiente.
- Se creó un respaldo actualizado y se restauró en una base separada. Las exportaciones de las 20 tablas preexistentes coincidieron por SHA-256; se conservó además el JAR anterior para recuperación.
- Flyway aplicó únicamente V3 y validó el historial. No se repitió baseline ni se modificaron V1/V2.
- Se confirmaron las dos claves foráneas con UPDATE/DELETE RESTRICT y sus dos índices.
- Las 20 tablas conservaron exactamente sus filas antes del reinicio, incluidos PDF y correlativo.
- Se instaló el mismo JAR que pasó Maven verify en el ensayo, comprobando su SHA-256, y se reinició el backend. Flyway e Hibernate validaron al arrancar.
- Interfaz, backend CSRF y proxy API respondieron 200; la API privada sin sesión respondió 401.
- Después del arranque se compararon de nuevo las 18 tablas comerciales e históricas con el respaldo: datos idénticos. Solo se excluyeron las dos tablas de sesión de esta segunda comparación por su actividad normal.
- No se añadieron datos comerciales de prueba ni se hizo push.

El respaldo, el JAR anterior y las evidencias se conservan en el perfil local del usuario, fuera del repositorio.

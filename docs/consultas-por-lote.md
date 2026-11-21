# Consultas por lote: alquileres y plantillas

## Alcance

Revisión dirigida del hallazgo AUD-09 y de las colecciones de plantillas. No constituye una prueba de carga general ni una garantía de tiempos de respuesta. Se midieron las sentencias preparadas mediante las estadísticas de Hibernate, después de flush y clear del contexto para evitar que la caché de primer nivel oculte consultas.

Los listados de clientes usan DTO planos; las búsquedas y listados revisados de cotizaciones ya cargan el cliente con JOIN FETCH. El listado paginado de alquileres ya consulta los estados físicos por lote. Se conservaron esas rutas.

## Mediciones reproducibles

| Escenario de ensayo | Antes, H2 | Después, H2 | Después, MySQL |
|---|---:|---:|---:|
| 1 equipo apto, sin cruces | 4 | 3 | 3 |
| 30 equipos aptos, sin cruces | 62 | 3 | 3 |
| 1 ítem asignado y 1 sin asignaciones | 4 | 3 | 3 |
| 20 ítems asignados y 1 sin asignaciones | 23 | 3 | 3 |
| 1 plantilla asociada y 1 vacía | 5 | 2 | 2 |
| 25 plantillas asociadas y 1 vacía | 53 | 2 | 2 |
| Sin equipos candidatos | 2 | 2 | 2 |
| Sin líneas de alquiler | 2 | 2 | 2 |

Cada plantilla asociada del ensayo tiene dos servicios y dos productos. Cada ítem asignado contiene unidades programada, entregada, devuelta y cancelada. El resultado conserva tres asignaciones: únicamente se excluye la cancelada, como en la regla anterior.

Las mediciones anteriores se obtuvieron antes de modificar los servicios: las seis verificaciones de límites fallaron precisamente por el crecimiento de consultas. Tras la corrección las diez pruebas pasaron en H2 y se repitieron sobre MySQL 8.0 en una base vacía migrada a V3.

No se infiere una reducción de latencia proporcional a estos números: depende del volumen, los índices, el servidor y la concurrencia. Los listados completos siguen transfiriendo todos sus resultados.

## Cambios

**Disponibilidad:** EquipoAlquilerRepository filtra equipos aptos mediante NOT EXISTS sobre los alquileres PROGRAMADA/ENTREGADA que cruzan las fechas. El estado físico ALQUILADO se resuelve en una única consulta por lote para los candidatos restantes. Se mantiene el orden por código y se evita consultar estados cuando la lista está vacía.

Se conservan las comparaciones estrictas: entregaPrevista < fin y devolucionPrevista > inicio. Dos intervalos que solo coinciden en su límite no se cruzan. La exclusión de la propia unidad para reprogramar sigue usando excepto.

La búsqueda por intervalo y el estado físico conservan su significado: una unidad entregada en un intervalo anterior puede aparecer para fechas futuras y sigue mostrando ALQUILADO hasta su devolución. Al registrar la entrega continúan las comprobaciones de estado existentes.

**Ítems:** una consulta agrupada por detalle y filtrada por la cotización devuelve los conteos de asignaciones. Las líneas sin filas reciben cero. No se ejecuta un COUNT por línea.

**Plantillas:** la primera consulta carga servicios y ordena por nombre e ID; una segunda consulta carga productos en el mismo contexto transaccional. Se usa LEFT JOIN FETCH para conservar plantillas sin asociaciones. Se evitan tanto las dos consultas lazy por plantilla como la multiplicación servicios × productos de cargar ambas colecciones en un único join.

No se modificaron los bloqueos, el aislamiento ni las comprobaciones de escritura de programar, reprogramar, entregar, devolver o cancelar. La búsqueda no reserva un equipo: la validación al guardar continúa siendo necesaria.

## Pruebas y ejecución

Archivo: backend/src/test/java/com/gestioncomercial/backend/alquiler/ConsultasPorLoteIntegrationTests.java.

La batería cubre cantidades crecientes de equipos/ítems/plantillas, resultados completos, asociaciones múltiples y vacías, cero asignaciones, estados activos e históricos, límites de fechas, exclusión propia, equipo no apto, validación del intervalo y cotización aceptada, exceso de cantidad y rechazo de un cruce al programar. Las filas se revierten por transacción.

Por defecto usa H2 y se incluye en Maven test/verify. Para repetir exclusivamente estas diez pruebas en MySQL:

- Crear una base vacía y aplicar V1/V2/V3 con Flyway.
- Usar una cuenta con SELECT/INSERT/UPDATE/DELETE limitada a esa base.
- Definir CONSULTAS_MYSQL_URL, CONSULTAS_MYSQL_USERNAME y CONSULTAS_MYSQL_PASSWORD en el proceso de prueba.
- La URL debe apuntar a 127.0.0.1:33319 y su base debe cumplir sistema_gestion_comercial_consultas_[0-9_]+. La comprobación se hace antes de configurar el contexto.
- Ejecutar desde backend: `.\mvnw.cmd -Dtest=ConsultasPorLoteIntegrationTests test`.
- Retirar esas variables y credenciales al finalizar.

En MySQL la prueba fuerza validate, desactiva la inicialización de SQL y usa el perfil test con autenticación deshabilitada; no crea usuarios de aplicación ni ejecuta migraciones desde las pruebas. No usar una base con trabajo real aunque su nombre cumpla el patrón. Las credenciales temporales del ensayo realizado fueron retiradas.

## Compatibilidad

No cambia el contrato JSON ni las rutas. No hay migración nueva, cambio de columnas o datos ni ajustes del frontend. El diseño y los pasos de la interfaz podrán evolucionar independientemente de esta optimización.

## Validación del paquete

Maven verify terminó con BUILD SUCCESS: 264 pruebas contabilizadas, 263 ejecutadas sin fallos ni errores y una prueba opcional de Postman omitida. Incluye las diez pruebas nuevas en H2, las once de integridad referencial en MySQL y las dos de lectura y validación de su esquema. La repetición independiente de las diez pruebas nuevas sobre MySQL también pasó. El JAR se generó con esta misma suite.

## Activación operativa

Completada el 21 de noviembre de 2026 tras la autorización de continuar:

- El código probado dd70ccb se incorporó por avance directo a codex/auditoria-correcciones.
- Se guardó el JAR anterior y se creó un respaldo completo actualizado, restaurado en una base independiente; sus 20 tablas preexistentes coincidieron por SHA-256.
- Se instaló el mismo JAR generado por la suite, comprobando su SHA-256. No hubo migración nueva: la base permanece en V3.
- Antes de reiniciar se verificó que las filas de las 20 tablas seguían idénticas al respaldo.
- El backend arrancó validando las migraciones y el esquema. Interfaz, CSRF directo y proxy API devolvieron 200; la API privada sin sesión devolvió 401.
- Después del arranque se compararon las 18 tablas comerciales e históricas, incluidos PDF y correlativo, con el respaldo restaurado: datos idénticos. Las dos tablas de sesión se excluyeron de esta segunda comparación porque cambian con su actividad normal.
- No se introdujeron registros comerciales de prueba en la instalación operativa ni se hizo push.

Los respaldos, los artefactos anteriores y las evidencias permanecen en el perfil local del usuario, fuera del repositorio.

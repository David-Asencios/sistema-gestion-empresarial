# Auditoría: primer paquete de correcciones

## Alcance

Se conserva la aplicación existente. Este paquete corrige AUD-04 (estados HTTP) y AUD-14 (verificación MySQL de lectura), y sustituye el registro de errores de AUD-18. No cambia tablas, cálculos, cotizaciones ni diseño del PDF.

El trabajo se realiza en la rama codex/auditoria-correcciones. Un commit anterior a las correcciones conserva el avance funcional recibido. Los respaldos de MySQL permanecen fuera del repositorio.

## Respuestas HTTP

GlobalExceptionHandler conserva los estados y cabeceras que Spring MVC aporta para errores de entrada:

| Situación | Estado |
|---|---:|
| Parámetro obligatorio o parte multipart ausente, JSON inválido | 400 |
| Recurso inexistente | 404 |
| Método HTTP no admitido | 405, conservando Allow |
| Respuesta solicitada no disponible | 406 |
| Archivo o solicitud demasiado grande | 413 |
| Tipo de contenido no admitido | 415 |
| Fallo interno inesperado | 500 |

El cuerpo mantiene el campo mensaje que consume Angular. Los errores internos añaden errorId y la cabecera X-Error-Id para relacionar el aviso con el log. El log guarda el identificador, tipo de excepción, punto de origen y tipo de causa; no imprime el mensaje, cuerpo de solicitud ni traza de la causa que podrían contener datos privados.

Los errores por campo y las reglas existentes mantienen sus manejadores. Los controles 401/403 de Spring Security siguen aplicándose.

Ejemplo: antes, omitir las fechas de una consulta de disponibilidad podía producir 500, como si el servidor hubiera fallado. Ahora produce 400, indicando que la solicitud debe corregirse.

## Verificación MySQL realmente separada

MySqlSchemaTests utiliza el perfil mysql-verify, definido exclusivamente en recursos de prueba:

- Hibernate valida el esquema; no crea ni actualiza tablas.
- No se ejecuta InicioAplicacion: no inicializa secuencia ni administrador.
- No se ejecutan scripts de datos.
- Se excluye el repositorio JDBC de sesiones, incluida su limpieza programada.
- Hikari entrega conexiones marcadas de solo lectura y los métodos de prueba usan transacciones de lectura.
- La cuenta de MySQL debe tener únicamente SELECT, sin permisos de escritura, roles adicionales ni GRANT OPTION. La prueba comprueba los permisos efectivos declarados.
- Las credenciales y la base se reciben en variables MYSQL_VERIFY_* independientes. No toma por defecto las credenciales operativas APP_DB_*.

No activar este perfil para usar la aplicación normalmente: es un perfil de diagnóstico. No combinarlo con el perfil test.

## Ejecutar la comprobación opcional

Primero restaurar un respaldo en una base de ensayo y crear para ella una cuenta SELECT. Estos pasos administrativos se hacen fuera de la prueba. Nunca usar root ni la cuenta operativa para esta comprobación.

Ejemplo de preparación, reemplazando las referencias por la base restaurada y una contraseña propia:

```sql
CREATE USER 'comercial_verificacion'@'127.0.0.1'
  IDENTIFIED BY 'REEMPLAZA_CON_UNA_CLAVE_PROPIA';
GRANT SELECT ON nombre_base_restaurada.*
  TO 'comercial_verificacion'@'127.0.0.1';
```

Desde backend, en PowerShell:

```powershell
$env:MYSQL_VERIFY = 'true'
$env:MYSQL_VERIFY_HOST = '127.0.0.1'
$env:MYSQL_VERIFY_PORT = '33319'
$env:MYSQL_VERIFY_DATABASE = 'nombre_base_restaurada'
$env:MYSQL_VERIFY_USERNAME = 'comercial_verificacion'
$claveLectura = Read-Host 'Contraseña de la cuenta SELECT' -AsSecureString
try {
    $env:MYSQL_VERIFY_PASSWORD = [Net.NetworkCredential]::new('', $claveLectura).Password
    .\mvnw.cmd test '-Dtest=MySqlSchemaTests'
} finally {
    Remove-Item Env:MYSQL_VERIFY, Env:MYSQL_VERIFY_HOST, Env:MYSQL_VERIFY_PORT,
      Env:MYSQL_VERIFY_DATABASE, Env:MYSQL_VERIFY_USERNAME, Env:MYSQL_VERIFY_PASSWORD -ErrorAction SilentlyContinue
    $claveLectura = $null
}
```

Sin MYSQL_VERIFY=true, esta comprobación se omite. La suite habitual mantiene H2 y sus bases aisladas.

## Pruebas del paquete

ErroresHttpIntegrationTests inicia un servidor temporal sobre H2 y envía HTTP real. Verifica parámetros y partes ausentes, JSON inválido, método y medio incorrectos, ruta inexistente, límites multipart por archivo y solicitud, y correlación de un fallo interno sin revelar su mensaje ni el de su causa.

MySqlSchemaTests comprueba el esquema, lectura de DTO, correlativo, exclusión de inicializadores y sesiones, conexiones de lectura y permisos SELECT.

La prueba HTTP limita los archivos a 1 KB y las solicitudes a 3 KB solo dentro de ese test. Los límites operativos de 15 MB por archivo y 16 MB por solicitud permanecen iguales.

## Reversión y siguientes paquetes

Las correcciones no necesitan migración de esquema. Se pueden revertir mediante el commit del paquete, conservando la línea base. No restaurar la base operativa por una simple reversión de este código.

El respaldo de seguridad se restauró en una base separada. La validación del respaldo incluye conteos y CHECKSUM de las 20 tablas, integridad económica, correlativo y comparación SHA-256 de los PDFs. La evidencia detallada de ejecución se guarda fuera del repositorio.

Quedan para los siguientes paquetes los límites de textos, asociaciones de plantillas, conceptos inactivos, formato de RUC, versiones de formularios y migraciones. Las dos cotizaciones antiguas siguen conservadas con la advertencia existente.

## Resultado ejecutado

La suite completa del paquete terminó con 217 casos contabilizados: 216 ejecutados sin fallos y una prueba opcional de Newman omitida. Esta ejecución incluyó las 9 pruebas HTTP nuevas y las 2 comprobaciones MySQL sobre la base restaurada con la cuenta SELECT. El frontend no se modificó en este paquete.

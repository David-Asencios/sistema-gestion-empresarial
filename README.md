# Sistema de Gestión Empresarial

Aplicación local para gestionar clientes, productos, servicios y cotizaciones. Usa Java 21, Spring Boot, Spring Security, MySQL 8 y Angular 21. El backend escucha en el puerto 8081 y la interfaz en el 4201.

## Primer arranque en Windows

Necesitas JDK 21, MySQL 8 y Node.js 24 con npm. Puedes ejecutar los comandos de PowerShell en dos pestañas de la terminal de IntelliJ IDEA, desde la raíz de esta copia.

### 1. Crear la base independiente

En MySQL Workbench, entra con un usuario autorizado para crear bases y cuentas. Cambia `REEMPLAZA_ESTA_CLAVE` por una contraseña de MySQL propia antes de ejecutar:

```sql
CREATE DATABASE IF NOT EXISTS sistema_gestion_comercial_app
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE USER 'comercial_app'@'localhost' IDENTIFIED BY 'REEMPLAZA_ESTA_CLAVE';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
ON sistema_gestion_comercial_app.* TO 'comercial_app'@'localhost';
```

La aplicación crea sus tablas al arrancar. La base empieza sin clientes, catálogos ni cotizaciones. La secuencia de códigos `COT-` es propia de esta base.

Las instalaciones vacías utilizan las migraciones Flyway. Antes de arrancar esta versión sobre una base existente, revisar [la línea base, migraciones y contratos de versión](docs/migraciones-y-versiones.md). No se inicializa automáticamente una línea base sobre datos existentes.

### 2. Levantar el backend

```powershell
Copy-Item .env.example .env
```

Abre `.env` y escribe en `APP_DB_PASSWORD` la contraseña de MySQL del paso anterior. En el primer arranque, el script te pedirá otra contraseña para la cuenta temporal de la aplicación.

```powershell
.\scripts\iniciar-backend.ps1 -PrimerInicio
```

En los arranques posteriores usa `.\scripts\iniciar-backend.ps1`. El usuario inicial de la aplicación es `admin`. Puedes elegir otro con `APP_ADMIN_USERNAME` en `.env` antes del primer inicio.

### 3. Levantar Angular

En la segunda terminal:

```powershell
Set-Location frontend
npm.cmd ci
npm.cmd start
```

Abre [la aplicación local](http://127.0.0.1:4201). Usa la cuenta `admin` y cambia la contraseña temporal en el primer acceso.

## Primer recorrido

1. Como **Administrador**, crea un producto o servicio y una cuenta **Comercial** desde Usuarios.
2. Ingresa con la cuenta Comercial y cambia su contraseña temporal.
3. Registra un cliente o elige uno activo.
4. Crea una cotización para ese cliente. Puedes añadir un asunto y los ítems y descuentos que correspondan.
5. Descarga el PDF y registra el envío. Registra después la respuesta del cliente.

Alcances y consideraciones aparece en el PDF. El comentario interno se guarda por separado y se puede editar después del envío. Administrador y Comercial lo pueden consultar dentro de la aplicación.

La cartera es compartida. Comercial puede gestionar clientes y cotizaciones, y consultar los catálogos. Administrador también puede mantener catálogos, gestionar cuentas y eliminar clientes sin cotizaciones cuando las reglas del negocio lo permiten.

El panel inicial muestra los totales de clientes y cotizaciones, junto con las cotizaciones recientes.

Las sesiones se guardan en MySQL. Caducan a los 30 minutos sin actividad o a las 8 horas desde el inicio. Puedes cerrar solo la sesión actual o todas las de tu cuenta. El cambio de contraseña, la desactivación y el cambio de rol revocan las sesiones afectadas. El límite de intentos se mantiene en memoria del proceso local.

## Pruebas

```powershell
Set-Location backend
.\mvnw.cmd test
```

La suite habitual usa H2 y cubre los permisos, el cambio de contraseña, la revocación y el flujo HTTP hasta el PDF, además de las reglas comerciales existentes.

La comprobación opcional sobre MySQL utiliza credenciales SELECT independientes y el perfil de prueba `mysql-verify`. Consulta [las correcciones de auditoría y la guía de verificación](docs/correcciones-auditoria-paquete-1.md) antes de habilitar `MYSQL_VERIFY=true`.

Las validaciones de textos, asociaciones de plantillas, conceptos inactivos y RUC se describen en [el segundo paquete de auditoría](docs/correcciones-auditoria-paquete-2.md).

La protección adicional de asociaciones mediante claves foráneas está activa en la copia independiente. El ensayo, la preservación de datos y la activación se documentan en [integridad de plantillas](docs/integridad-plantillas.md).

La reducción de consultas repetidas en disponibilidad, asignaciones y plantillas se describe en [consultas por lote](docs/consultas-por-lote.md), con mediciones y pruebas en H2 y MySQL.

La revisión de avisos npm y OSV, las actualizaciones probadas y sus límites se detallan en [dependencias y seguridad](docs/dependencias-seguridad.md).

El repositorio independiente está conectado a [GitHub](https://github.com/David-Asencios/sistema-gestion-empresarial). Las comprobaciones automáticas ya pasaron su primera ejecución: [ver GitHub Actions](https://github.com/David-Asencios/sistema-gestion-empresarial/actions/workflows/comprobaciones.yml). Su alcance y validación se describen en [integración continua](docs/integracion-continua.md).

```powershell
Set-Location frontend
npm.cmd ci
npm.cmd run build
```

Los documentos de diseño originales están en [docs](docs). La colección en [postman](postman) corresponde a los contratos comerciales de la etapa previa a la autenticación.

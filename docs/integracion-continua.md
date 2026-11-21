# Comprobaciones automáticas con GitHub Actions

Estado: conectado y validado en GitHub el 21 de noviembre de 2026. El repositorio privado independiente es David-Asencios/sistema-gestion-empresarial y la rama principal es main. Se subió el historial revisado; las tres comprobaciones de la primera ejecución terminaron correctamente. El sistema no se desplegó ni se modificó la base de trabajo.

## Qué ocurrirá al usar GitHub

El archivo .github/workflows/comprobaciones.yml define el flujo **Comprobaciones del proyecto**. Se ejecutará con cada push, al abrir o actualizar una pull request y de forma manual mediante workflow_dispatch, según las reglas de eventos de GitHub.

Tiene tres comprobaciones independientes:

| Comprobación | Qué revisa |
|---|---|
| Backend y MySQL de ensayo | Migra dos bases nuevas, ejecuta la suite H2 y las pruebas MySQL habilitadas, y empaqueta el backend. |
| Frontend y auditoria npm | Instala desde package-lock.json, compila Angular y audita todas las dependencias y las de producción por separado. |
| Dependencias Java y OSV | Prueba el propio control de seguridad, obtiene el inventario Maven y busca avisos por coordenadas y versión exacta. |

Un fallo en pruebas, compilación, instalación o auditoría deja la comprobación en rojo. Las auditorías y la compilación del frontend tienen pasos independientes después de instalar, para que un aviso no oculte el resultado de compilación. El flujo no corrige dependencias automáticamente ni despliega la aplicación.

En la pestaña **Actions** de GitHub podrás abrir cada ejecución, ver el paso que falló y descargar sus resultados. Se conservan siete días: resúmenes de pruebas del backend, auditorías npm e inventario/informe Java. Los artefactos se intentan guardar también al fallar; no se suben volcados de base, archivos .env, PDF reales ni el workspace completo.

Los eventos y permisos se documentan en [la referencia oficial de workflows](https://docs.github.com/actions/using-workflows/workflow-syntax-for-github-actions).

## Aislamiento de datos

El trabajo backend usa un contenedor desechable mysql:8.0.34, correspondiente a la versión MySQL con la que se ha trabajado. Expone el puerto 33319 únicamente en el runner de ensayo; ese 127.0.0.1 no es tu ordenador.

scripts/ci/mysql-ensayo.sql crea exclusivamente:

- sistema_gestion_comercial_integridad_101: validación de esquema con cuenta SELECT.
- sistema_gestion_comercial_integridad_102: pruebas de restricciones con cuenta SELECT/INSERT/UPDATE/DELETE.

Flyway aplica V1, V2 y V3 a ambas bases vacías. Se inicializa un correlativo de prueba en la primera. Los CREATE fallan si ya existe un destino: no se borran ni reutilizan bases previas. No ejecutar este SQL en una instalación con trabajo real.

Las claves ci-only-* del workflow son credenciales públicas de bases efímeras del runner; no corresponden a cuentas del negocio. No requiere secretos de tu instalación. Las pruebas habituales mantienen el perfil H2 y las MySQL usan las variables de ensayo explícitas. No se carga el .env local.

Newman continúa siendo una comprobación opcional omitida; el flujo HTTP independiente de esa herramienta sí se ejecuta. Las diez pruebas de consultas por lote usan H2 dentro de la suite; su repetición adicional en MySQL sigue siendo un ensayo separado, descrito en consultas-por-lote.md.

## Control Java

scripts/ci/auditar_java.py usa Python 3.12 y su biblioteca estándar, sin instalar paquetes Python. Recibe el árbol Maven JSON y consulta POST /v1/querybatch de OSV en lotes de 100 paquetes. Unifica coordenadas repetidas conservando sus ámbitos y sigue la paginación por paquete.

- Salida 0: consulta completa sin coincidencias.
- Salida 1: hay avisos; se guardan los identificadores y enlaces para revisión.
- Salida 2: no se pudo completar el control o el inventario/respuesta son inválidos.

Un fallo de red no equivale a cero vulnerabilidades. El control reintenta fallos de conexión, rechaza inventarios vacíos/incompletos y detecta tokens de paginación repetidos. También rechaza coordenadas internas com.gestioncomercial antes de enviar la consulta: si se introducen módulos privados habrá que revisar su tratamiento, no publicar sus nombres por accidente.

Solo se envían nombres y versiones de bibliotecas públicas, no código ni datos comerciales. No hay lista de supresiones. Ante un nuevo aviso, revisar el alcance y la corrección antes de decidir; no desactivar el control para obtener un verde.

OSV no sustituye una revisión de seguridad completa: no cubre todos los orígenes de avisos, bibliotecas desconocidas, plugins Maven, JDK, Node/npm globales, MySQL o el sistema operativo. Véase [el análisis previo de dependencias](dependencias-seguridad.md) y [la API oficial OSV](https://google.github.io/osv.dev/post-v1-querybatch/).

## Versiones y permisos del workflow

Se usa ubuntu-24.04, Java 21 Temurin, Node 24.18.0, npm 11.16.0 y Python 3.12. Las acciones oficiales están fijadas a commits completos, verificados contra sus publicaciones:

| Acción | Publicación comprobada |
|---|---|
| actions/checkout | v7.0.1 |
| actions/setup-java | v6.3.0 |
| actions/setup-node | v7.1.0 |
| actions/setup-python | v7.1.0 |
| actions/upload-artifact | v7.0.2 |

El token tiene contents: read y checkout no conserva credenciales. Se usa pull_request, sin pull_request_target, no se interpolan títulos ni mensajes de usuarios en comandos y no hay pasos de publicación. Hay límites de tiempo y cancelación de ejecuciones anteriores para la misma referencia.

Las cachés de Maven y npm aceleran descargas; no reemplazan npm ci ni el lockfile. Se suben únicamente las rutas seleccionadas de resultados. Revisión de los inputs: [setup-java](https://github.com/actions/setup-java), [setup-node](https://github.com/actions/setup-node) y [upload-artifact](https://github.com/actions/upload-artifact).

## Validación local completada

- actionlint 1.7.12, descargado de su publicación oficial y verificado con su checksum: sintaxis y expresiones del workflow sin errores. Esta ejecución no incluyó shellcheck ni pyflakes externos.
- Ocho pruebas del control OSV: inventario, ámbitos, respuestas incompletas, paginación, tokens repetidos, lotes y códigos de salida ante avisos/fallos.
- Consulta real OSV desde el nuevo script: 143 paquetes, cero coincidencias.
- SQL, permisos y migraciones equivalentes a los de CI, ejecutados contra dos bases locales nuevas y exclusivas de ensayo, nunca contra la base operativa. Las cuentas temporales se retiraron al terminar.
- Maven verify: 264 pruebas contabilizadas, 263 ejecutadas sin fallos ni errores y una comprobación Newman omitida.
- npm ci limpio, build de producción y las dos auditorías npm correctos, sin avisos de vulnerabilidades. Continúa el aviso de optimización CommonJS de quill-delta.

Los comandos locales se ejecutaron primero en Windows con Java 21 y MySQL 8.0.34; no había Docker local disponible. Posteriormente la primera ejecución en GitHub confirmó también el runner Ubuntu y el contenedor MySQL de ensayo, con los tres trabajos correctos.

## Cómo repetirlo manualmente

Desde la raíz, con Python 3.12:

```powershell
python -m unittest discover -s scripts/ci -p "test_*.py" -v
```

Desde backend, para generar inventario (comillas necesarias en PowerShell):

```powershell
.\mvnw.cmd --batch-mode --no-transfer-progress org.apache.maven.plugins:maven-dependency-plugin:3.10.0:tree "-DoutputType=json" "-DoutputFile=target/dependencias.json"
```

De vuelta en la raíz:

```powershell
python scripts/ci/auditar_java.py --tree backend/target/dependencias.json --output backend/target/auditoria-osv.json
```

Para backend y frontend se mantienen los comandos habituales documentados en README. No ejecutar el SQL de CI sobre tu base para intentar habilitar las pruebas MySQL manualmente; usar bases desechables y las instrucciones de los ensayos.

## Activación en GitHub completada

1. Se verificó que el repositorio nuevo del usuario era privado, estaba vacío y permitía subir cambios.
2. Gitleaks 8.30.1 revisó los 14 commits del primer envío, con resultados redactados: no detectó secretos. También se revisaron los archivos versionados e históricos; no se subieron .env reales, respaldos ni PDF de clientes.
3. Se configuró origin, se avanzó main sin perder commits y se publicó mediante push normal, sin force. main quedó siguiendo origin/main.
4. [La primera ejecución de GitHub Actions](https://github.com/David-Asencios/sistema-gestion-empresarial/actions/runs/44955173317), correspondiente al commit ae0b75f, terminó con los tres trabajos en success: backend/MySQL, frontend/npm y dependencias Java/OSV.

Para impedir merges con errores, queda configurar estas comprobaciones como obligatorias en las reglas de la rama. El workflow no activa por sí solo esa protección. El repositorio sigue privado; prepararlo para portafolio público requiere revisar además documentación, capturas y contenido empresarial.

El usuario creó el remoto; se conectó y se subió el proyecto después de su indicación. No se cambiaron la visibilidad, reglas de ramas, secretos ni despliegues. El backend, frontend y diseño del sistema continúan como estaban; no fue necesario reiniciarlos.

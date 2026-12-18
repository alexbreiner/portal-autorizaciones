# Registro de decisiones — DS-FS-20261118-hlpi
Inicio: 20:16 · Fin de la Parte 1: 21:00 · Fin: 22:11

## Supuestos
| # | Supuesto | Por qué lo asumí | Qué cambiaría si es falso |
|---|---|---|---|
| S-01 | Los 90 días de carencia se cuentan en días calendario **hasta la fecha programada**, no hasta la fecha de solicitud | La cobertura aplica cuando se presta el servicio; un afiliado en el día 80 puede radicar algo programado para el día 95 | Cambiar `fechaProgramada` por la fecha de hoy en una línea de `ReglasElegibilidad` y las filas del borde 89/90 de la prueba |
| S-02 | Una **urgencia con valor > $6.000.000 se aprueba** (no espera auditoría previa) y queda marcada `auditoria_posterior` | La atención inicial de urgencias no puede esperar a un auditor; la norma obliga a prestarla | Mover el chequeo del tope antes del bloque de urgencias; la prueba «urgencia sobre el tope» cambia de APROBADA a PENDIENTE_AUDITORIA |
| S-03 | **RETIRADO se rechaza incluso en urgencias** | Un retirado no es afiliado («persona con un plan vigente»); la excepción de urgencias es para mora y carencia | Mover la regla de urgencia antes de RETIRADO |
| S-04 | Las urgencias también exigen fecha programada entre hoy y +180 días, y su vigencia es fecha programada + 30 | El contrato no distingue por tipo | Validación condicional por tipo |
| S-05 | El tope es estricto: **6.000.000 exacto se aprueba**; 6.000.001 va a auditoría | «Si supera 6.000.000» | Cambiar `>` por `>=` y la fila del tope exacto |
| S-06 | El orden mora → carencia → tope: una solicitud en mora o en carencia se **rechaza** aunque supere el tope | No tiene sentido enviar a auditoría algo que no tiene cobertura | Reordenar las reglas |
| S-07 | El identificador `afiliado_id` no es dato sensible (es interno de la aseguradora) y puede ir al borrador y a los logs | La política nombra diagnóstico y número de documento | Quitarlo de logs y del borrador; tras recargar habría que volver a buscar al afiliado |
| S-08 | Las **observaciones** se tratan como potencialmente clínicas: no van a almacenamiento del navegador ni a logs | Es texto libre y la gente escribe ahí el cuadro clínico | Si se garantiza que no tienen datos clínicos, se podrían agregar a `CamposSeguros` |
| S-09 | El portal nuevo es el único consumidor del contrato nuevo; el portal actual se reemplaza | Lo dice el contexto | Versionar el GET (`/v2`) o mantener el formato anterior con límite (RIESGOS R-06) |
| S-10 | El id público `AUT-<n>` sale de una secuencia de base de datos (arranca en 771208, el siguiente al del ejemplo) | El ejemplo muestra ids correlativos | Si deben ser no adivinables, usar UUID o ULID como identificador público |

## Decisiones

### D-01 Spring Boot 3.5 + Java 17 (no Boot 4) con Gradle
- **Tema:** stack
- **Contexto:** el enunciado pide Spring Boot; el equipo tiene JDK 17. start.spring.io solo ofrece Boot 4.x. Hay que elegir también la herramienta de construcción.
- **Alternativas consideradas:** Boot 4.0 (lo más nuevo, pero trae Jackson 3 y cambios en pruebas: riesgo de perder tiempo en una prueba de 120 min); Boot 3.5 (estable, API conocida, soportado). Construcción: Maven (declarativo y conocido, pero el recurso fuera del módulo no funcionaba en el IDE) frente a Gradle (más flexible para copiar recursos compartidos y ejecuciones incrementales).
- **Decisión:** Boot 3.5.16, Java 17 (toolchain), **Gradle 9.9 con wrapper** (no hay que instalar Gradle). El corte empezó con Maven y se migró a Gradle: IntelliJ no copiaba el recurso compartido `../contrato` al compilar con su builder, mientras que con Gradle la tarea `processResources` lo copia igual en consola y en el IDE (que delega en Gradle).
- **Por qué:** menor riesgo con el tiempo disponible; nada del problema necesita Boot 4.
- **Consecuencias y trade-offs:** habrá que migrar a Boot 4 más adelante (deuda baja).
- **Dónde se ve:** `backend/build.gradle`, `backend/gradlew`.

### D-02 Arquitectura por capas organizada por funcionalidad
- **Tema:** arquitectura
- **Contexto:** dos endpoints y dos entidades; hay que poder extenderlo sin reescribir.
- **Alternativas consideradas:**
  - **Clean Architecture / hexagonal completa** (capas `domain`, `application`, `infrastructure`; puertos de entrada y salida; adaptadores). Pros: el dominio no depende de Spring ni de JPA, la persistencia se cambia sin tocar los casos de uso y cada caso de uso es explícito. Contras en este contexto: modelos de dominio duplicados de las entidades JPA, mapeadores, interfaces con una sola implementación y unos 10–15 archivos más para 2 endpoints y 2 entidades. Más código de estructura que de lógica, sin un requisito que lo pida (una sola base, una sola entrada HTTP, sin integraciones externas).
  - **Capas técnicas globales** (`controllers/`, `services/`, `repositories/`). Pros: convencional. Contras: dispersa en varias carpetas lo que cambia junto.
  - **Capas dentro de paquetes por funcionalidad, con el dominio puro aislado** (elegida).
- **Decisión:** paquetes `afiliado`, `autorizacion`, `catalogo`, `comun`; dentro de cada uno, controlador delgado → servicio → repositorio. La regla de negocio (`ReglasElegibilidad`) es una función pura sin Spring, sin JPA y sin reloj: es el núcleo que Clean Architecture protegería, y ya está protegido.
- **Por qué:** aplica la regla de dependencias donde aporta valor (el dominio no conoce la infraestructura) sin pagar la ceremonia de los puertos donde hoy no aporta. Para el tamaño del corte, el riesgo principal era equivocarse en la regla, no cambiar de base de datos.
- **Consecuencias y trade-offs:** el servicio de aplicación (`AutorizacionService`) depende directamente de los repositorios Spring Data (no hay puertos de salida). Si mañana cambia la persistencia, el cambio toca el servicio, pero no la regla ni sus pruebas.
- **Cuándo pasaría a Clean Architecture (condiciones de cambio):** si el servicio suma más fuentes o destinos (por ejemplo, consultar el estado del afiliado en el sistema de afiliaciones en lugar de la tabla local, o publicar eventos para auditoría médica), más de una entrada (colas o cargas por lotes además de HTTP) o un cambio de motor de persistencia.
- **Ruta de migración (sin reescribir):**
  1. `ReglasElegibilidad`, `Decision` y los enums pasan tal cual a `domain`.
  2. Se crean los puertos de salida `AfiliadoRepositoryPort` y `AutorizacionRepositoryPort` en `application`, con las operaciones que hoy usa el servicio (`buscarAfiliado`, `buscarPorClave`, `guardar`, `pagina`).
  3. `AutorizacionService` se divide en los casos de uso `RadicarAutorizacion` y `ConsultarHistorial`, que dependen de los puertos.
  4. Los repositorios Spring Data y las entidades JPA pasan a `infrastructure.persistence` como adaptadores que implementan los puertos.
  5. El controlador queda como adaptador de entrada en `infrastructure.web`.

  Las pruebas de la regla no cambian; las de integración siguen validando el contrato HTTP.
- **Dónde se ve:** `backend/src/main/java/co/saludandina/autorizaciones/`; el núcleo puro en `autorizacion/ReglasElegibilidad.java`.

### D-03 H2 en memoria (modo PostgreSQL) + Flyway
- **Tema:** datos
- **Contexto:** el evaluador debe poder correr todo con un comando; la medición de rendimiento necesita 5.000 filas.
- **Alternativas consideradas:** PostgreSQL en Docker (más fiel a producción, pero exige Docker al evaluador y más tiempo de arranque); Testcontainers (ídem, más lento); H2 en memoria (cero instalación).
- **Decisión:** H2 en memoria con `MODE=PostgreSQL` y migraciones Flyway en SQL; `ddl-auto=validate` para que Hibernate confirme que el esquema cuadra con las entidades.
- **Por qué:** reproducible en cualquier equipo con solo el JDK.
- **Consecuencias y trade-offs:** los datos se pierden al reiniciar; los planes de ejecución de H2 no son los de PostgreSQL (RIESGOS R-10). La siembra de 5.000 filas usa `SYSTEM_RANGE` (propio de H2) y por eso vive aparte, en `db/carga-local`, que no se usaría en producción.
- **Dónde se ve:** `application.properties`, `db/migration/V1`, `V2`, `db/carga-local/V3`.

### D-04 Regla de elegibilidad como función pura con orden explícito
- **Tema:** diseño
- **Contexto:** reglas con excepciones cruzadas (urgencias contra mora y carencia; tope contra urgencia).
- **Alternativas consideradas:** validar el estado al inicio del servicio y lanzar 403/422 (no distingue el tipo de servicio y niega urgencias); patrón Strategy o cadena de responsabilidad con una clase por regla (extensible, pero esconde el orden en la configuración); una función pura con `if` en orden.
- **Decisión:** `ReglasElegibilidad.evaluar(estado, ingreso, tipo, fechaProgramada, valor) → Decision`, en el orden RETIRADO → URGENCIA → EN_MORA → carencia → tope → aprobada.
- **Por qué:** el orden **es** la regla de negocio; leído de arriba a abajo se entiende y se prueba con una tabla. Son 5 reglas: una cadena de clases sería sobreingeniería.
- **Consecuencias y trade-offs:** si llegan a ser 15 reglas por plan, habría que pasar a una tabla de reglas o a Strategy.
- **Dónde se ve:** `ReglasElegibilidad.java`, `ReglasElegibilidadTest.java`.

### D-05 Rechazo de negocio = 201 con estado RECHAZADA
- **Tema:** diseño
- **Contexto:** «una solicitud negada también queda registrada».
- **Alternativas consideradas:** 422 con el motivo (no hay recurso creado ni trazabilidad, y el cliente lo trata como error); 201 con estado.
- **Decisión:** 201 con `estado: RECHAZADA` y un `motivo` redactado para leérselo al paciente (por ejemplo, desde qué fecha podrá autorizarse en el caso de carencia).
- **Por qué:** la negación es un resultado de negocio que se registra, no un error técnico.
- **Dónde se ve:** `AutorizacionController`, `ReglasElegibilidad` (motivos).

### D-06 Idempotencia del POST con `Idempotency-Key` obligatoria
- **Tema:** datos
- **Contexto:** duplicados por doble clic y red inestable (INCIDENTE.md); la diálisis legítimamente se repite.
- **Alternativas consideradas:** `UNIQUE(afiliado_id, cups)` (niega tratamientos legítimos); deduplicar por ventana de tiempo (afiliado + cups + fecha en los últimos N segundos: heurística que falla en ambos sentidos); deshabilitar solo el botón (no cubre reintentos por red ni recargas); clave de idempotencia generada por el cliente.
- **Decisión:** cabecera obligatoria (8–64 caracteres), índice único `(afiliado_id, clave_idempotencia)` y una huella SHA-256 de los datos. Misma clave con mismos datos → 200 con la autorización original y la cabecera `Idempotent-Replayed`. Misma clave con otros datos → 409. Si dos peticiones llegan a la vez, el índice decide y el perdedor recibe la ganadora (sin `@Transactional` en `radicar`, para poder capturar la violación).
- **Por qué:** distingue el **mismo intento** de una **solicitud nueva**, que es lo único que separa un duplicado de una sesión legítima.
- **Consecuencias y trade-offs:** contrato más exigente (es obligatoria; un consumidor viejo tendría que enviarla). Las claves no expiran (se guardan con la autorización: 36 bytes por fila, aceptable).
- **Dónde se ve:** `AutorizacionService.radicar`, `V1__esquema.sql`, `AutorizacionApiTest` (3 pruebas).

### D-07 GET paginado por cursor (keyset), 20 por defecto y máximo 50
- **Tema:** rendimiento
- **Contexto:** afiliados con 1.500–5.200 autorizaciones; meta < 300 ms y < 100 KB; causa raíz del incidente.
- **Alternativas consideradas:** límite + offset (simple, pero se degrada en páginas profundas y repite o salta filas si entran nuevas); devolver todo y virtualizar en el cliente (sigue moviendo 6 MB por la red de las sedes); cursor por `(fecha_solicitud, id)`.
- **Decisión:** cursor opaco (Base64 de `fecha|id`), consulta `WHERE (fecha < f OR (fecha = f AND id < i)) ORDER BY fecha DESC, id DESC`, pidiendo una fila de más para saber si hay otra página (sin `COUNT`).
- **Por qué:** costo constante sin importar la profundidad; estable ante inserciones; usa el índice compuesto.
- **Consecuencias y trade-offs:** no se puede saltar a la «página 37» ni mostrar el total (no hace falta en ventanilla). El contrato cambia respecto al portal actual (RIESGOS R-06).
- **Dónde se ve:** `AutorizacionRepository`, `Cursor.java`, `AutorizacionService.historial`.

### D-08 Índice `(afiliado_id, fecha_solicitud DESC, id DESC)` y proyección de columnas
- **Tema:** datos
- **Contexto:** el GET filtra por afiliado y ordena por fecha.
- **Alternativas consideradas:** índice solo por `afiliado_id` (ordena en memoria las 5.000 filas); índice compuesto.
- **Decisión:** índice compuesto, y la consulta proyecta a `FilaHistorial` (6 columnas) en vez de cargar la entidad.
- **Por qué:** la base lee solo las filas de la página ya ordenadas; el diagnóstico ni siquiera se lee (minimización).
- **Dónde se ve:** `V1__esquema.sql`, `FilaHistorial.java`.

### D-09 FK simple en `Autorizacion` (sin `@ManyToOne`)
- **Tema:** datos
- **Contexto:** la autorización solo necesita el id del afiliado.
- **Alternativas consideradas:** `@ManyToOne(fetch = LAZY)` (navegable, pero con riesgo de N+1 y `LazyInitializationException`); columna `afiliadoId` con la FK en la base.
- **Decisión:** columna simple; la integridad la garantiza la FK de la tabla.
- **Dónde se ve:** `Autorizacion.java`.

### D-10 Reglas de entrada en un JSON compartido entre servidor y cliente
- **Tema:** patrón
- **Contexto:** «validación coherente en cliente y servidor».
- **Alternativas consideradas:** duplicar las reglas a mano en Java y TypeScript (se desalinean); generar el cliente desde OpenAPI (los patrones sí, pero el catálogo y los mensajes no, y montarlo toma más tiempo); un JSON con patrón CIE-10, límites y catálogo que ambos leen.
- **Decisión:** `contrato/reglas-solicitud.json`. Gradle lo copia al classpath (`processResources`) y Angular lo importa (`resolveJsonModule`). El validador del servidor es una clase propia (no Bean Validation) para poder leer los límites del JSON y devolver todos los errores a la vez.
- **Por qué:** una sola fuente de verdad, incluido el catálogo CUPS, que además se necesita en el `<select>` sin agregar un endpoint.
- **Consecuencias y trade-offs:** los mensajes siguen escritos en ambas capas (iguales, pero duplicados); las anotaciones de Bean Validation no sirven aquí. Cambiar el catálogo exige volver a desplegar ambas capas.
- **Dónde se ve:** `contrato/`, `ReglasSolicitud.java`, `ValidadorSolicitud.java`, `reglas-solicitud.ts`.

### D-11 Jackson estricto y errores sin eco de valores
- **Tema:** seguridad
- **Contexto:** `valor_estimado` entero; los mensajes de error de Jackson incluyen el valor recibido.
- **Alternativas consideradas:** dejar los valores por defecto de Jackson (240000.5 se truncaría en silencio y el mensaje repetiría el valor); deserialización estricta con un manejador propio.
- **Decisión:** `accept-float-as-int=false`, `allow-coercion-of-scalars=false`; el manejador traduce a `{campo, mensaje}` sin repetir lo que se recibió; el 500 registra solo el tipo de excepción.
- **Dónde se ve:** `application.properties`, `ManejadorErrores.java`.

### D-12 Logs y `toString()` sin datos sensibles; `Cache-Control: no-store`
- **Tema:** seguridad
- **Contexto:** política: ni diagnóstico ni documento completo en registros ni en disco de las IPS.
- **Alternativas consideradas:** confiar en la disciplina de quien escriba los logs (frágil); enmascarar con un filtro de logback (útil como defensa adicional, pero esconde el problema); no tener esos datos en ningún objeto que se pueda registrar.
- **Decisión:** el log de radicación solo lleva id, afiliado, cups y estado; `toString()` de las entidades y de la solicitud excluye esos datos; el log de bind de Hibernate está apagado; el filtro agrega `no-store` para que el navegador no guarde el JSON en la caché de disco.
- **Dónde se ve:** `AutorizacionService`, `SolicitudAutorizacion.toString`, `CabecerasSeguridadFilter`, prueba `losRegistrosNoContienenDiagnosticoNiDocumento`.

### D-13 Documento enmascarado en el servidor
- **Tema:** seguridad
- **Contexto:** la pantalla muestra los 4 últimos dígitos.
- **Alternativas consideradas:** enviar el documento completo y enmascarar en Angular (el número completo quedaría en la red, en DevTools y en la caché); enmascarar en la API.
- **Decisión:** la API devuelve `documento_enmascarado: "****9002"`; el número completo nunca sale del servidor. La pantalla lo lee como «CC terminado en 9002» (más claro para lectores de pantalla).
- **Dónde se ve:** `Afiliado.documentoEnmascarado`, `afiliado-ficha.component.ts`.

### D-14 Reloj inyectable en America/Bogota
- **Tema:** diseño
- **Contexto:** fechas de negocio en Bogotá; pruebas que no dependan del día en que se corren.
- **Alternativas consideradas:** `LocalDate.now()` con la zona del servidor (en UTC corre un día después de las 19:00); fijar la zona de la JVM (efecto global y frágil); un `Clock` como bean.
- **Decisión:** bean `Clock` en America/Bogota, configurable con `app.reloj.fijo` (las pruebas usan el 18/11/2026). En el cliente, `hoyEnBogota()` con `Intl.DateTimeFormat`.
- **Dónde se ve:** `RelojConfig.java`, `application-test.properties`, `reglas-solicitud.ts`.

### D-15 Angular 18 standalone con signals, contenedor + presentación
- **Tema:** diseño
- **Contexto:** una pantalla con búsqueda, ficha, formulario e historial.
- **Alternativas consideradas:** NgRx (demasiado para una pantalla); un componente único (difícil de probar y de mantener); un contenedor dueño del estado con signals y componentes de presentación con `input()`/`output()`.
- **Decisión:** `RadicacionPageComponent` (estado y API) + `AfiliadoFicha`, `AutorizacionesLista` (presentación, OnPush) + `SolicitudForm` (formulario con su validación y borrador). Sin router (una sola pantalla) y sin `@angular/animations` (no se usan). Carpetas por rol: `core/` (contrato tipado, acceso a la API y reglas de validación, compartidos y sin pantallas) y `features/radicacion/` (`radicacion-page/` contenedor, `components/` presentación, `services/` estado local). Una pantalla nueva es otra carpeta en `features/` que reutiliza `core/`. Es el equivalente en Angular al MVC del backend: el servicio de API y los modelos son el modelo, el contenedor coordina como controlador y los componentes de presentación son la vista.
- **Por qué:** estado local y explícito, cambios de detección acotados y cada pieza se prueba por separado.
- **Dónde se ve:** `frontend/src/app/core/` y `frontend/src/app/features/radicacion/`.

### D-16 Conservar lo digitado sin violar la política de datos
- **Tema:** seguridad
- **Contexto:** 5.2 pide no perder lo digitado ante caída o recarga; la sección 6 prohíbe diagnóstico y documento en cualquier almacenamiento del navegador; los equipos son compartidos y hay autoservicio.
- **Alternativas consideradas:**
  1. Todo el formulario en localStorage (cumple 5.2, **viola la política**, persiste al cerrar el navegador).
  2. Cifrar el borrador en el navegador (la llave también estaría en el navegador: es ocultar, no proteger).
  3. Borrador en el servidor (cumple todo, pero agrega endpoint y entidad fuera de alcance y no sirve si la caída es de red).
  4. Separar los campos por sensibilidad.
- **Decisión:** (4).
  - **En memoria** (el formulario) se conserva todo; una caída de red no borra nada y el reintento usa la misma clave.
  - En **sessionStorage** solo afiliado, servicio, fecha, valor y la clave de idempotencia (el tipo `CamposSeguros` impide pasar el diagnóstico por error).
  - **Nunca** diagnóstico ni observaciones: tras una recarga se piden de nuevo con un aviso.
  - `beforeunload` advierte antes de salir con cambios; `autocomplete="off"` evita que el autocompletado del navegador guarde el diagnóstico en disco.
  - El borrador se borra al radicar o al cambiar de paciente.
- **Por qué:** la política es una restricción dura y 5.2 se cumple en lo esencial: con red caída no se pierde nada, y tras una recarga solo se redigitan 2 campos. La clave persistida evita además duplicar si la recarga ocurre en mitad del envío (si el diagnóstico se redigita igual, el servidor devuelve la autorización original).
- **Consecuencias y trade-offs:** riesgo residual aceptado (RIESGOS R-03): servicio, fecha y valor quedan en sessionStorage mientras la pestaña está abierta. sessionStorage en lugar de localStorage: se pierde al cerrar la pestaña (a propósito).
- **Dónde se ve:** `borrador-solicitud.service.ts`, `solicitud-form.component.*`, pruebas de almacenamiento.

### D-17 Autenticación: no implementada; integración propuesta
- **Tema:** seguridad
- **Contexto:** «asume una auxiliar ya autenticada y documenta cómo se integraría».
- **Alternativas consideradas:** sesión con cookie en un BFF (los tokens no llegan al navegador, ideal para equipos compartidos); SPA con OIDC + PKCE y tokens en memoria; usuario y contraseña propios (descartado).
- **Decisión (propuesta):** proveedor OIDC corporativo. Preferencia: **BFF con cookie `HttpOnly; Secure; SameSite=Strict`**, para que ningún token quede en el almacenamiento del navegador de un equipo compartido; si no hay BFF, SPA con Authorization Code + PKCE y tokens solo en memoria. La API como *resource server* JWT (`spring-boot-starter-oauth2-resource-server`) que valide la IPS de la auxiliar (claim) y registre quién radicó (`radicado_por`, columna nueva). Sesiones cortas con cierre por inactividad (autoservicio).
- **Dónde se ve:** solo aquí y en RIESGOS R-09.

### D-18 Timeout de 15 s en el cliente y manejo de errores por tipo
- **Tema:** operación
- **Contexto:** el gateway corta a los 30 s y la conectividad de las sedes es inestable.
- **Alternativas consideradas:** sin timeout (la auxiliar espera 30 s y vuelve a hacer clic); reintento automático (puede reintentar varias veces en silencio y confundir); timeout + reintento manual con la misma clave.
- **Decisión:** `timeout(15000)`. Errores: 400 → al campo; 404 → mensaje; 409 → avisa que ya se radicó con otros datos y renueva la clave; red, timeout o 5xx → «sus datos siguen, reintente sin riesgo de duplicar».
- **Dónde se ve:** `autorizaciones-api.service.ts`, `radicacion-page.component.ts`.

### D-19 Accesibilidad WCAG 2.2 AA
- **Tema:** diseño
- **Contexto:** requisito no funcional; auxiliares que usan teclado y filas largas.
- **Decisión:**
  - Etiquetas asociadas; `aria-describedby` con la ayuda y el error de cada campo; `aria-invalid`.
  - Resumen de errores con `role="alert"` y foco en el primer campo con error.
  - Resultado en una región `aria-live` que recibe el foco.
  - Foco visible de 3 px, objetivos de al menos 44 px, contraste AA y estado con texto (no solo color).
  - Enlace «Saltar al contenido», `lang="es"` y tabla con `scope` y `caption`.
  - Región desplazable de la tabla enfocable con el teclado.
- **Alternativas consideradas:** una librería de componentes (Material) (más peso y estilos que adaptar, para 5 campos).
- **Dónde se ve:** plantillas y `styles.css`; prueba axe con las etiquetas wcag2a, wcag2aa, wcag21aa y wcag22aa.

### D-20 Estrategia de pruebas
- **Tema:** pruebas
- **Contexto:** un solo comando; riesgos principales: urgencias, duplicados, datos sensibles y rendimiento.
- **Decisión:**
  - Servidor:
    - Prueba de tabla de la regla (16 casos con bordes).
    - Validador (19).
    - Integración de los dos endpoints con MockMvc, H2 y migraciones reales (18), incluidos idempotencia, 409, cursor y logs sin datos sensibles.
    - **Rendimiento por HTTP real** con 5.000 filas: GET p95 9 ms / 4,2 KB y POST con 20 concurrentes p95 96 ms. La prueba falla si se pasan las metas.
  - Cliente (Karma, Chrome headless):
    - Validadores con los mismos bordes que el servidor.
    - Borrador (qué se guarda y qué no).
    - Pantalla con `HttpTestingController`: búsqueda, cursor, validación y foco, doble clic, caída de red con reintento con la misma clave, 400 por campo, rechazo con motivo, almacenamiento sin datos sensibles y **axe sin violaciones**.
  - `test.sh` / `test.ps1` corren todo.
- **Alternativas consideradas:** e2e con Playwright contra la app real (más fiel, pero más lento de montar; la integración de cada capa cubre el contrato); Jest en lugar de Karma (más rápido, pero hay que configurarlo; Karma viene con Angular 18).
- **Qué NO probé y por qué:**
  - e2e navegador + API real: lo probé solo a mano (curl a través del proxy de Angular). Lo siguiente sería un Playwright.
  - Firefox y Edge automatizados: las pruebas corren en Chrome; solo uso APIs estándar (`Intl`, `crypto.randomUUID`, `input type=date`) soportadas por los tres.
  - INP real con el perfilador: la pantalla nunca tiene más de 20 filas por página más las que cargue «Ver más» (no medido con Lighthouse).
  - PostgreSQL real: corre sobre H2.
  - Accesibilidad manual con lector de pantalla: solo axe, que detecta cerca del 50 % de los problemas.

### D-21 Lo que decidí NO construir
- **Tema:** proceso
- **Decisión:** sin endpoint de catálogo (viaja en el JSON compartido); sin borrador en el servidor; sin autenticación (D-17); sin virtualización de la lista (con paginación no hace falta); sin Docker ni despliegue; sin OpenAPI generado; sin Lombok (pocas clases, y así `toString()` está bajo control para no filtrar datos).
- **Por qué:** el enunciado pide un solo corte vertical; cada uno de estos puntos agrega superficie sin resolver un requisito pedido.

## Lo que dejé fuera y por qué
- **Autenticación y autorización por IPS:** fuera de alcance por enunciado; diseño en D-17. Bloquea la salida a producción (R-09).
- **Compatibilidad del GET para el portal actual** (`/v2` o adaptador): no hay consumidores identificados en el enunciado (S-09).
- **Auditoría posterior de urgencias sobre el tope:** queda marcada (`auditoria_posterior`), pero no hay flujo ni pantalla para el auditor.
- **CSP y cabeceras de seguridad del servidor web** que sirve Angular: dependen del despliegue.

## Si tuviera más tiempo
1. Testcontainers con PostgreSQL y `EXPLAIN` del GET para confirmar el uso del índice.
2. Playwright e2e en Chrome, Edge y Firefox (incluida la recarga en mitad del envío) y axe en el e2e.
3. Medición de INP con Lighthouse CI sobre AF-88412.
4. OpenAPI publicado y prueba de contrato de consumidor.
5. Botón «Terminar atención» que limpie la pantalla y el borrador (autoservicio), y cierre por inactividad.
6. Expiración y limpieza de claves de idempotencia si el volumen lo exige.

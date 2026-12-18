# Portal de autorizaciones — corte vertical (DS-FS-20261118-hlpi)

Radicación de autorizaciones de servicios de salud para Salud Andina: API Spring Boot + pantalla Angular.

| Carpeta | Contenido |
|---|---|
| `backend/` | API REST (Java 17, Spring Boot 3.5, Gradle, JPA, Flyway, H2 en modo PostgreSQL) |
| `frontend/` | Pantalla de radicación (Angular 18, standalone, Reactive Forms) |
| `contrato/reglas-solicitud.json` | Reglas de entrada y catálogo CUPS **compartidos** por servidor y cliente |
| `DECISIONES.md`, `INCIDENTE.md`, `RIESGOS.md`, `GUIA-EXTENSION.md` | Documentación de la prueba |

## Requisitos

- JDK 17 (`JAVA_HOME` apuntando a él). Gradle no hace falta: se usa el wrapper `gradlew`.
- Node 20+ y npm (probado con Node 22). Chrome instalado para las pruebas del cliente.

## Probar todo con un solo comando

```bash
./test.sh          # Git Bash / Linux / macOS
.\test.ps1         # PowerShell
```

Corre las pruebas del servidor (`gradlew test`: reglas, validación, integración de endpoints y medición de
rendimiento) y las del cliente (`ng test` en Chrome headless: validadores, borrador, pantalla y revisión axe).

## Ejecutar la aplicación

```bash
# Terminal 1
cd backend && ./gradlew bootRun                 # http://localhost:8080
# Terminal 2
cd frontend && npm ci && npm start              # http://localhost:4200 (proxy hacia :8080)
```

Abre http://localhost:4200 y busca `AF-88412` (5.000 autorizaciones), `AF-30122` (en mora: prueba la urgencia
`890701`), `AF-20517` (en carencia) o `AF-40211` (retirado).

## Backend

```bash
cd backend
./gradlew bootRun             # Windows: gradlew.bat bootRun   -> http://localhost:8080
./gradlew test                # pruebas unitarias, de integración y de rendimiento
```

En IntelliJ IDEA: abrir la carpeta `backend/` como proyecto Gradle (JDK 17). Con la opción por defecto
*Build and run using: Gradle*, el JSON compartido de `contrato/` se copia al classpath igual que en consola.

La base es H2 en memoria: se crea en cada arranque con las migraciones de `src/main/resources/db/migration`
(esquema + 5 afiliados de ejemplo) y `db/carga-local` (AF-88412 con 5.000 autorizaciones para medir el peor caso).

### Contrato de la API

**POST /autorizaciones** — cabecera obligatoria `Idempotency-Key` (8–64 caracteres `[A-Za-z0-9-]`, el cliente envía un UUID).

```json
{ "afiliado_id": "AF-10233", "cups": "881602", "codigo_diagnostico": "K80.2",
  "fecha_programada": "2026-11-25", "valor_estimado": 240000, "observaciones": "texto libre" }
```

| Respuesta | Cuándo |
|---|---|
| `201` `{ "id", "estado", "motivo", "vigente_hasta" }` | Solicitud nueva. Un rechazo de negocio también es `201` con `estado: RECHAZADA` y `motivo` |
| `200` + `Idempotent-Replayed: true` | Reintento con la misma clave y los mismos datos: devuelve la autorización ya creada, no crea otra |
| `400` `{ "errores": [ { "campo", "mensaje" } ] }` | Validación (todos los errores a la vez) o falta la clave |
| `404` | El afiliado no existe |
| `409` | La clave ya se usó con datos distintos |

Reglas del plan (en `ReglasElegibilidad`, en este orden): RETIRADO → RECHAZADA · URGENCIA → APROBADA aunque esté
en mora o en carencia · EN_MORA → RECHAZADA · menos de 90 días de antigüedad a la fecha programada → RECHAZADA ·
valor > $6.000.000 → PENDIENTE_AUDITORIA · si no, APROBADA con `vigente_hasta` = fecha programada + 30 días.

**GET /afiliados/{afiliado_id}/autorizaciones?limite=20&cursor=...** — paginado por cursor (límite 1–50, por defecto 20).

```json
{
  "afiliado": { "id": "AF-88412", "nombre": "Héctor Lasso Rueda", "tipo_documento": "CC",
                "documento_enmascarado": "****9002", "plan": "Oro", "estado": "ACTIVO" },
  "autorizaciones": [ { "id": "AUT-776209", "fecha_solicitud": "2026-11-17T00:00:00-05:00", "cups": "399501",
                        "descripcion_servicio": "Hemodiálisis", "estado": "APROBADA", "motivo": null,
                        "vigente_hasta": "2026-12-19" } ],
  "siguiente_cursor": "MjAyNi0xMS0xNl..."
}
```

Para la página siguiente se envía `cursor=<siguiente_cursor>`; `null` indica que no hay más. El GET nunca devuelve
el diagnóstico ni el número de documento completo. Todas las respuestas llevan `Cache-Control: no-store`.

### Medición de rendimiento

`RendimientoTest` levanta el servidor real y mide por HTTP contra AF-88412 (5.000 autorizaciones). Imprime:

```
RENDIMIENTO GET AF-88412 (5.000 filas): p95=9 ms, tamaño=4263 bytes, muestras=300
RENDIMIENTO POST 20 concurrentes: p95=96 ms, muestras=400
```

Metas del enunciado: GET p95 < 300 ms y < 100 KB; POST p95 < 200 ms con 20 concurrentes. La prueba falla si no se cumplen.

## Frontend

```bash
cd frontend
npm ci
npm start                                           # ng serve con proxy.conf.json hacia el backend
npx ng test --watch=false --browsers=ChromeHeadless # pruebas + axe
```

Estructura (`src/app/`): `core/` tiene lo compartido sin pantallas; `features/` tiene una carpeta por pantalla,
con el contenedor, sus componentes de presentación y sus servicios.

```
src/app/
├── core/
│   ├── api/                    modelos.ts · autorizaciones-api.service.ts
│   └── validacion/             reglas-solicitud.ts (+ spec)
└── features/radicacion/
    ├── radicacion-page/        contenedor (+ spec)
    ├── components/             afiliado-ficha/ · autorizaciones-lista/ · solicitud-form/
    └── services/               borrador-solicitud.service.ts (+ spec)
```

| Archivo | Capa | Rol |
|---|---|---|
| `core/api/modelos.ts` | Contrato | Tipos del JSON de la API |
| `core/api/autorizaciones-api.service.ts` | Acceso a datos | Llamadas HTTP (timeout de 15 s, cabecera `Idempotency-Key`) |
| `core/validacion/reglas-solicitud.ts` | Reglas | Validadores construidos desde `contrato/reglas-solicitud.json` (mismos mensajes que el servidor) |
| `features/radicacion/radicacion-page/` | Contenedor | Estado de búsqueda, historial paginado y envío; habla con la API |
| `features/radicacion/components/afiliado-ficha/` | Presentación | Nombre, documento enmascarado, plan y estado |
| `features/radicacion/components/autorizaciones-lista/` | Presentación | Tabla paginada con "Ver más" (cursor) |
| `features/radicacion/components/solicitud-form/` | Presentación + formulario | Validación accesible y conservación de lo digitado |
| `features/radicacion/services/borrador-solicitud.service.ts` | Estado local | En sessionStorage solo campos no sensibles y la clave de idempotencia |

## Autenticación (no incluida)

El corte asume una auxiliar ya autenticada. Ver `DECISIONES.md` (D-17) para la integración propuesta con
OpenID Connect + PKCE y el servidor como resource server JWT.

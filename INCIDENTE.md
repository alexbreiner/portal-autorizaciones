# Análisis del incidente — «el portal duplica autorizaciones de los pacientes de diálisis»

Fuente: registros del portal actual del 27/10/2026, 08:01–08:09 (api, gateway, base de datos y monitoreo del navegador).

## 1. Resumen

El portal **no duplica por sí solo**. Lo que pasa es una cadena que empieza en el contrato del GET:

> GET sin paginación devuelve el historial completo (4.500–5.200 filas, 6 MB, 8–9 s) → el navegador
> intenta pintarlo todo y se congela (tareas largas de ~5 s, heap de 1,9 GB) → la auxiliar cree que el clic
> no funcionó y vuelve a pulsar «Radicar» → el botón no se bloquea y el POST no es idempotente → **dos
> autorizaciones legítimas para el mismo servicio, con 2 s de diferencia**.

Solo afecta a los afiliados con miles de autorizaciones (crónicos: diálisis y oncología, unos 3.100). Por eso la
coordinadora lo ve en «pacientes de diálisis».

**La restricción única por afiliado + servicio que se propone es incorrecta** (ver §5): impediría atenciones legítimas.

## 2. Evidencia, agrupada por afiliado

| Afiliado | GET (api) | Navegador | POST | ¿Duplicado? |
|---|---|---|---|---|
| AF-10233 | 138 ms, 2,9 KB | — | 08:01:15 AUT-771201 (881602); 08:08:12 AUT-771207 (890201) | No (servicios distintos, 7 min de diferencia) |
| AF-20517 | 151 ms, 4,2 KB | — | 08:06:02 AUT-771204 | No |
| AF-30122 | 129 ms, 1,8 KB | — | — | — |
| AF-40211 | 144 ms, 2,2 KB | — | — | — |
| AF-10988 | 133 ms, 3,4 KB | — | — | — |
| **AF-88412** | **8.412 ms, 6,3 MB, 4.911 filas** | longtask **5.120 ms** (Edge) | 08:02:16 AUT-771202 y 08:02:18 AUT-771203, **ambos 399501** | **Sí** — `clic_repetido intervalo=1900ms` a las 08:02:19 |
| **AF-91007** | **7.930 ms, 5,8 MB, 4.520 filas** | longtask **4.740 ms** (Chrome) → **pestaña sin respuesta, heap 1,9 GB** | ninguno | No llegó a radicar: la pestaña murió |
| **AF-77310** | 1.º intento: **504 del gateway a 30.000 ms**, la API siguió leyendo 5.187 filas; 2.º: **9.105 ms, 6,6 MB** | longtask **5.480 ms** (Firefox) | 08:06:34 AUT-771205 y 08:06:36 AUT-771206, **ambos 399501** | **Sí** — `clic_repetido intervalo=2100ms` |

Métricas de las 08:09: `p95_get=7.9s` contra `p95_post=104ms`; `p75_inp=3900ms`, `sesiones_afectadas=3 de 41`;
base de datos `cpu=38% consultas_lentas=0`.

Patrón: **los 3 afiliados con más de 4.500 autorizaciones son los únicos con GET lento, congelamiento del
navegador y (en 2 de 3) duplicados**. Los demás responden en unos 140 ms. Pasa en los tres navegadores, así que
no es un problema de uno en particular.

## 3. Hipótesis consideradas y descartadas

| Hipótesis | Evidencia en contra | Veredicto |
|---|---|---|
| **La base de datos es lenta** (falta un índice) | `consultas_lentas=0`, `cpu=38%`. El tiempo es proporcional a las filas y bytes transferidos, no a la consulta | Descartada como causa. Hay un costo de leer 5.000 filas, pero el problema es pedirlas todas |
| **El pool de conexiones es pequeño** (subir de 20) | El pool sube a `20/20, espera_max=310ms` justo cuando hay GET de 8–9 s en curso (08:06:20). Es **consecuencia**: cada GET largo retiene una conexión. El POST sigue en unos 100 ms | Descartada. Agrandar el pool solo esconde el síntoma y daña la base con más carga |
| **El gateway corta muy pronto** (subir el timeout) | El 504 a los 30 s (AF-77310) es un GET que de todas formas tardó 9 s en el reintento y **dejó la API leyendo para un cliente que ya se había ido** (`filas_leidas=5187`) | Descartada. Más timeout = más conexiones retenidas |
| **Red inestable en las sedes** | Los demás afiliados de la misma franja responden en unos 140 ms. El POST duplicado llegó dos veces con éxito (201 y 201), no hubo errores de red | Descartada para este caso (sí es un riesgo general, ver RIESGOS.md) |
| **Un bug del servidor inserta dos veces** | Hay dos POST distintos en el log (dos peticiones HTTP), cada uno con su id, separados ~2 s y precedidos por `clic_repetido` | Descartada: el servidor hizo lo que le pidieron dos veces |
| **La auxiliar radicó dos veces a propósito** | Intervalo de 1,9–2,1 s tras una tarea larga de ~5 s: es el patrón de «no respondió, vuelvo a hacer clic» | Descartada. Es un problema de diseño, no de la persona |

## 4. Causa raíz (por capa)

1. **Servidor, contrato del GET:** `GET /afiliados/{id}/autorizaciones` devuelve **todo** el historial. Con la
   conservación legal de 15 años y crónicos de 1.500–5.200 autorizaciones, la respuesta crece sin límite (6 MB).
2. **Cliente, renderizado:** la pantalla pinta miles de filas de una vez en el hilo principal: tareas largas de
   ~5 s, INP p75 de 3,9 s, hasta matar la pestaña.
3. **Cliente, envío:** el botón «Radicar» no se deshabilita mientras se envía y no hay indicador de progreso.
4. **Servidor, POST:** no es idempotente: dos peticiones iguales crean dos autorizaciones.

1 y 2 causan el congelamiento; 3 y 4 convierten el congelamiento en un duplicado. Corregir solo una capa no basta:
aunque el GET sea rápido, una red lenta o un doble clic siguen pudiendo duplicar si el POST no es idempotente.

## 5. Sobre la restricción única por afiliado + servicio

**No se recomienda.** Respuesta para la coordinación de red:

- El glosario es explícito: *«un mismo servicio puede autorizarse muchas veces al mismo afiliado; por ejemplo, la
  hemodiálisis se autoriza tres veces por semana»*. Con `UNIQUE(afiliado_id, cups)`, la **segunda sesión de
  diálisis de la semana fallaría**: se negaría un tratamiento vital a justamente los pacientes que hoy se quejan.
- Variantes como «única por afiliado + servicio + fecha» también fallan: un paciente puede necesitar dos
  radiografías el mismo día, o una corrección legítima.
- Lo que distingue un duplicado de una solicitud legítima **no está en los datos del servicio, sino en la
  intención**: ¿es el mismo intento de radicar o uno nuevo? Eso lo sabe el cliente, y se expresa con una **clave
  de idempotencia por solicitud**.

## 6. Cómo lo previene esta solución (partes 1 y 2)

| Capa | Cambio | Dónde |
|---|---|---|
| Servidor | GET **paginado por cursor** (20 por defecto, máximo 50), solo con las columnas necesarias, sobre el índice `(afiliado_id, fecha_solicitud DESC, id DESC)`. Costo constante aunque el afiliado tenga 5.000 o 50.000 filas | `AutorizacionRepository`, `AutorizacionService.historial`, `V1__esquema.sql` |
| Servidor | POST **idempotente**: cabecera `Idempotency-Key` obligatoria + índice único `(afiliado_id, clave_idempotencia)`. Un reintento devuelve la misma autorización (200 `Idempotent-Replayed`). La misma clave con otros datos da 409. Dos reintentos simultáneos: el índice único decide y el perdedor recibe la autorización ganadora | `AutorizacionService.radicar`, `V1__esquema.sql` |
| Cliente | Lista paginada con «Ver más» (20 filas en el DOM, no 5.000) | `autorizaciones-lista.component.ts` |
| Cliente | Botón deshabilitado y «Radicando…» durante el envío; un segundo clic se ignora | `solicitud-form.component.*`, `radicacion-page.component.ts` |
| Cliente | Clave generada al abrir la solicitud y **reutilizada en cada reintento** (también tras recargar la página) hasta tener una respuesta definitiva | `borrador-solicitud.service.ts` |
| Cliente | Timeout de 15 s: ante una caída se conserva lo digitado y se ofrece reintentar sin riesgo | `autorizaciones-api.service.ts` |

**Verificación (automatizada, en `./test.sh`):**

- `RendimientoTest`: GET de AF-88412 con 5.000 filas sembradas, **p95 = 9 ms y 4,2 KB** (meta < 300 ms y < 100 KB).
  POST con 20 concurrentes, p95 = 96 ms.
- `AutorizacionApiTest.reintentoConLaMismaClaveNoDuplica`, `mismaClaveConOtrosDatosDevuelve409` y
  `mismoServicioConOtraClaveSiSeAutoriza` (la diálisis repetida sigue funcionando).
- `radicacion-page.component.spec.ts`: «ignora el doble clic mientras se envía» y «si se cae la conexión conserva
  lo digitado y reintenta con la MISMA clave».

## 7. Acciones recomendadas para el portal actual (mientras se reemplaza)

1. Inmediato y de bajo riesgo: deshabilitar el botón «Radicar» al primer clic (solo cliente).
2. Limitar el GET actual (por ejemplo, los últimos 50 registros) mientras llega el contrato paginado, coordinado
   con los consumidores (ver RIESGOS.md R-06).
3. Conciliar los duplicados ya creados: buscar pares (afiliado, cups, fecha_programada) creados con menos de
   10 s de diferencia y revisarlos con auditoría. **No** borrarlos automáticamente.
4. Monitoreo: alertas por tamaño de respuesta del GET (> 100 KB) y por `clic_repetido` en el navegador.

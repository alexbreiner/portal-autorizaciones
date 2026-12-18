# Guía para extender el corte de radicación

Para quien va a agregar una regla del plan o un campo a la solicitud. Léela completa antes de tocar código: los
**límites** (§1) importan más que los pasos.

## 1. Lo que no se negocia (y por qué)

| Regla | Por qué existe | Qué pasa si la rompes |
|---|---|---|
| **Diagnóstico y documento completo nunca van a logs, a almacenamiento del navegador ni a la respuesta del GET** | Política de seguridad: los equipos de las IPS son compartidos y algunos los usan pacientes en autoservicio | Fuga de historia clínica. Hay pruebas que fallan si aparece en logs o en sessionStorage |
| **Un rechazo de negocio es 201 con `estado: RECHAZADA` y un `motivo` legible**, no un 4xx | La solicitud negada también se registra (obligación legal) y la auxiliar le lee el motivo al paciente | El cliente lo mostraría como error técnico y no quedaría trazabilidad |
| **Las reglas del plan viven solo en `ReglasElegibilidad`** (función pura) | Se prueba con una tabla, sin base de datos ni reloj; el orden queda explícito | Reglas repartidas en el controlador o en el cliente que nadie prueba juntas |
| **El orden de las reglas importa**: RETIRADO → URGENCIA → EN_MORA → carencia → tope | La atención inicial de urgencias se autoriza aunque haya mora o carencia (norma) | Negar una urgencia tiene impacto legal y en la salud |
| **El POST es idempotente** (`Idempotency-Key`) | Red inestable y doble clic producían duplicados (ver INCIDENTE.md) | Vuelven los duplicados. **Nunca** «arregles» duplicados con un `UNIQUE(afiliado_id, cups)`: la diálisis se autoriza 3 veces por semana |
| **El GET siempre paginado** (máximo 50) | Hay afiliados con 5.000+ autorizaciones y se conservan 15 años | Respuestas de 6 MB y navegador congelado |
| **Fechas de negocio en America/Bogota** con el `Clock` inyectado (servidor) y `hoyEnBogota()` (cliente) | El servidor corre en UTC: de 19:00 a 24:00 «hoy» sería mañana | Carencias y vigencias corridas un día |
| **Las reglas de entrada están en `contrato/reglas-solicitud.json`** | Servidor y cliente validan igual con los mismos mensajes | Validación divergente entre capas |

## 2. Mapa: qué archivo cambiar según el caso

| Quiero… | Servidor (`backend/src/main/...`) | Cliente (`frontend/src/app/`: `core/` compartido, `features/radicacion/` pantalla) | Pruebas |
|---|---|---|---|
| Agregar o cambiar una **regla del plan** | `autorizacion/ReglasElegibilidad.java` | Normalmente nada (el cliente muestra `estado` y `motivo`) | Fila nueva en `ReglasElegibilidadTest` + caso en `AutorizacionApiTest` |
| Cambiar un **límite o formato de entrada** o el **catálogo** | `contrato/reglas-solicitud.json` (ambas capas lo leen) | Nada más | `ValidadorSolicitudTest` y `reglas-solicitud.spec.ts` con el nuevo borde |
| Agregar un **campo** a la solicitud | Migración `db/migration/V{n}__*.sql` → `Autorizacion` → `SolicitudAutorizacion` → `ValidadorSolicitud` → `AutorizacionService.huella` | `modelos.ts` → `reglas-solicitud.ts` (validador) → `solicitud-form.component.*` → ¿va al borrador? (§4) | Ambas capas + axe |
| Agregar un **estado de afiliado** | Migración (CHECK de `afiliado.estado`) + `EstadoAfiliado` + regla | `modelos.ts` (`EstadoAfiliado`) + etiqueta en `afiliado-ficha.component.ts` | Tabla de reglas |

## 3. Ejemplo completo: nuevo estado `SUSPENDIDO_POR_FRAUDE`

> Regla: si el afiliado está suspendido por fraude, ninguna solicitud se aprueba directamente; ni siquiera las
> urgencias. Todas quedan `PENDIENTE_AUDITORIA`.

**Paso 1. Migración** (nunca edites una migración ya aplicada: crea una nueva).
`backend/src/main/resources/db/migration/V4__estado_suspendido_por_fraude.sql`:

```sql
ALTER TABLE afiliado DROP CONSTRAINT ck_afiliado_estado;
ALTER TABLE afiliado ADD CONSTRAINT ck_afiliado_estado
    CHECK (estado IN ('ACTIVO', 'EN_MORA', 'RETIRADO', 'SUSPENDIDO_POR_FRAUDE'));
```

**Paso 2. Enum** `afiliado/EstadoAfiliado.java`: agrega `SUSPENDIDO_POR_FRAUDE`.

**Paso 3. Regla**, en `ReglasElegibilidad.evaluar`, **antes** del bloque de urgencias (porque debe ganarle):

```java
if (estadoAfiliado == EstadoAfiliado.SUSPENDIDO_POR_FRAUDE) {
    return new Decision(EstadoAutorizacion.PENDIENTE_AUDITORIA,
            "El afiliado tiene una novedad en revisión; un médico auditor debe aprobar la solicitud.",
            null, false);
}
```

Actualiza también el comentario del orden al inicio de la clase. Fíjate en el motivo: se le lee al paciente,
así que no dice «fraude» (dato sensible y acusatorio).

**Paso 4. Prueba de tabla primero**: en `ReglasElegibilidadTest.casos()` agrega al menos:

```java
Arguments.of("fraude, programado", SUSPENDIDO_POR_FRAUDE, ANTIGUO, PROGRAMADO, PROGRAMADA, 240_000L, PENDIENTE_AUDITORIA),
Arguments.of("fraude, urgencia: también va a auditoría", SUSPENDIDO_POR_FRAUDE, ANTIGUO, URGENCIA, PROGRAMADA, 240_000L, PENDIENTE_AUDITORIA),
```

La prueba parametrizada ya comprueba que un estado distinto de APROBADA tenga motivo y no tenga vigencia.

**Paso 5. Cliente**: en `core/api/modelos.ts` agrega el valor a `EstadoAfiliado`; en `features/radicacion/components/afiliado-ficha/afiliado-ficha.component.ts` agrega la
etiqueta en `ETIQUETAS` y un texto en `advertencia()`. TypeScript estricto te marcará el `ETIQUETAS` incompleto,
así que no se te puede olvidar. Agrega en `src/styles.css` la clase `.insignia-SUSPENDIDO_POR_FRAUDE`.

**Paso 6. Verifica**: `./test.sh` desde la raíz. Después, a mano: arranca la app y comprueba que la ficha y el
resultado se ven bien con el teclado (Tab) y que axe sigue en verde.

## 4. Si agregas un campo a la solicitud: ¿puede ir al borrador?

El borrador (`borrador-solicitud.service.ts`) sobrevive a recargas guardando en **sessionStorage** solo campos no
sensibles. Antes de agregar el campo a `CamposSeguros`, pregúntate:

- ¿Es dato clínico (diagnóstico, medicamentos, resultados) o identifica a la persona (documento, teléfono,
  dirección)? → **No va al borrador.** Se conserva solo en memoria (el propio formulario) y se redigita tras una
  recarga. Avísalo en el texto de ayuda del campo.
- ¿Es texto libre? → Tampoco: la gente escribe datos clínicos en texto libre (por eso las observaciones no se
  guardan).
- Agrégalo también a `AutorizacionService.huella()`: si no, un reintento con la misma clave y distinto valor de
  ese campo no se detectaría como conflicto (409).

## 5. Lista de verificación antes de abrir el PR

- [ ] La regla está en `ReglasElegibilidad` y respeta el orden; el comentario del orden está actualizado.
- [ ] Prueba de tabla con el caso nuevo **y sus bordes** (por ejemplo, día 89/90, tope exacto, tope + 1).
- [ ] Migración nueva (`V{n+1}__...`), sin editar las anteriores; corre desde cero con `./gradlew test`.
- [ ] Límites o catálogo cambiados en `contrato/reglas-solicitud.json`, no en código duplicado.
- [ ] Mensajes de error iguales en servidor y cliente.
- [ ] Ningún log, `toString()`, mensaje de error ni almacenamiento del navegador contiene diagnóstico o documento.
- [ ] Si cambiaste la respuesta del GET o del POST: README actualizado y consumidores avisados (RIESGOS.md R-06).
- [ ] `./test.sh` en verde (incluye rendimiento y axe).
- [ ] Probé con el teclado: foco visible, errores anunciados, nada que solo se distinga por color.
- [ ] Entrada en `DECISIONES.md` si tomaste una decisión que otro podría cuestionar.

## 6. Errores comunes

- **Validar el estado del afiliado al principio y rechazar todo lo que esté en mora.** Rompe las urgencias.
- **Responder 422/403 a un rechazo de negocio.** Es 201 con `RECHAZADA` (queda registrado).
- **`LocalDate.now()` sin el reloj.** Usa el `Clock` inyectado; si no, las pruebas dependen del día en que se corren.
- **Agregar `@ManyToOne` a `Autorizacion` "para tener el afiliado a mano".** El historial no lo necesita, y si se
  carga perezosamente fuera de la transacción da `LazyInitializationException` (además `open-in-view` está apagado).
- **Usar `innerHTML` para mostrar el motivo.** Angular escapa la interpolación `{{ }}`; con `innerHTML` abres un XSS.
- **Guardar "solo por esta vez" el formulario completo en localStorage** para que no se pierda. Viola la política
  (ver §4).
- **Subir el límite del GET a 5.000 "porque el usuario quiere ver todo".** Agrega filtros (por estado o vigencia)
  y sigue paginando.

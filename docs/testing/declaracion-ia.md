# Declaración y plan de uso de IA

PeopleBikes · Grupo 3 · Entrega final 07/12/2026

Cada integrante declara lo suyo. Esta sección cubre la **Parte B (calidad)**, hecha por Julián Mauro
con Claude Code. La sección de la Parte A la completa Agustín Pulido.

## 1. IA usada para testear (Parte B)

### Herramienta

| | |
|---|---|
| Herramienta | **Claude Code** (app de escritorio de Claude, pestaña Code), con el modelo **Claude Opus 5.5** (`claude-opus-5-5`) |
| Cuándo | 06/12/2026, sobre la rama `julian-final` |
| Modo de trabajo | Claude Code lee el repo, corre comandos (Maven, Docker, Node) y propone y aplica cambios. Para el trabajo largo y paralelo (tests de varios módulos, la matriz de trazabilidad) lanzó subagentes, cada uno en una copia aislada del repo (*git worktree*), y después se revisó e integró lo que devolvió cada uno. |
| Commits | Todos los commits de la Parte B en `julian-final` (`git log final-integracion..julian-final`) tienen la línea `Co-Authored-By: Claude Opus 5.5`. Están hechos con la identidad de git de Julián, que los revisa y los tiene que poder explicar ([para-la-defensa.md](para-la-defensa.md) resume qué prueba cada uno). En el historial del repo hay además 5 commits con autor `Claude`, de la Parte A. |

### Para qué se usó

| Tarea | Qué hizo la IA | Qué se verificó y cómo |
|---|---|---|
| Tests unitarios y de integración de los módulos de la Parte B (puntos 23 a 25) | Escribió los tests a partir del código de cada service, con el criterio "un test por regla de negocio, nombres que digan la regla" | La suite completa corrió 3 veces seguidas con el mismo resultado (865 tests, y 874 con los arreglos de D-27, D-28 y D-30 y los de SonarQube). PIT (mutation testing) confirma que los tests fallan si se rompe la lógica: 87,7 % de los mutantes detectados. Cada test que encontró un bug se corrió **sin el arreglo** para ver que fallaba |
| E2E con Playwright (27) | Los 5 escenarios y sus helpers | 3 corridas seguidas, 5/5 |
| Carga con k6 (29) | El script, la preparación de datos y los umbrales | Corrida completa de 5 minutos con 50 usuarios; resultado en `carga/resultados/` |
| Seguridad (30 a 32) | Adaptó el script SEC, agregó SEC-11 y SEC-12, armó los scripts de ZAP y Trivy | Cada hallazgo se reprodujo a mano con `curl` antes de registrarlo o descartarlo |
| CI, gitleaks, Sonar (11, 13, 14) | El workflow y las configuraciones | `actionlint` sin errores; gitleaks corrido sobre todo el historial |
| Análisis estático y accesibilidad (14, 38) | Corrió SonarQube local y Lighthouse, arregló lo que marcaron y escribió la auditoría de Lighthouse sobre Playwright (con la sesión iniciada) | SonarQube se volvió a correr hasta dar 0 hallazgos; cada falso positivo quedó justificado al lado del código o en `sonar-project.properties`. El test de Lighthouse se corrió contra el build anterior a los arreglos (falla en los tres grupos) y contra el final (pasa) |
| Postman y contrato (35, 37) | La colección (generada por `postman/generar-coleccion.py`) y la validación contra `/api/docs` | Corrida con Newman contra la app levantada; resultado en `postman/resultados/` |
| Documentos del QA (40 a 48) | Borradores de plan, historias, casos, matriz, informes | Todo número sale de una corrida guardada; la matriz se armó cruzando cada criterio con el test que lo prueba |
| Bugs | Diagnóstico y arreglo de D-10 a D-25, D-27, D-28 y D-30 a D-32 (D-27 y D-28 son de la Parte A: primero se registraron sin tocar su código y después el grupo pidió arreglarlos, en commits aparte); diagnóstico de D-26 (Parte A, sin tocar) | Test que reproduce el bug, falla antes y pasa después. D-27 y D-28 se reprodujeron además con un script HTTP contra la app, antes y después del arreglo (`docs/testing/evidencias/defectos/`) |

### Prompts representativos

1. **Pedido general** (de Julián, al empezar): *"Necesito que agarres este archivo [PARTE-B.md] y resuelvas
   todos los puntos. Pedime intervención para lo que necesites."* Con eso Claude Code armó un plan por
   punto y preguntó lo que no podía decidir solo: cómo instalar las herramientas (imágenes de Docker),
   si subir Spring Boot de versión para cerrar CVE, un commit por punto, y si inventar las historias de
   usuario (se decidió que sí, porque no hay usuarios reales).
2. **Encargo a un subagente** (resumido): *"Subí la cobertura de los services de admin, auditoría y
   monitoreo. Un test por regla de negocio, con nombres que digan la regla. Cada `@SpringBootTest` con
   su propia base H2. Si un test encuentra un bug, arreglalo y contame cómo reproducirlo. Corré PIT por
   módulo y explicá los mutantes que sobrevivan."*
3. **Encargo de verificación** (resumido): *"Para cada escenario de las historias, encontrá el test que
   lo prueba, leé el test y el código, y decime si el texto del escenario coincide con lo que la app
   hace de verdad. No inventes nombres de tests: cada uno que cites tiene que existir."*

### Qué se aceptó, qué se corrigió y qué se descartó

**Aceptado** (después de correrlo): los tests de los módulos, los scripts de carga, seguridad, ZAP,
Trivy y Newman, el CI, la auditoría de Lighthouse, y los arreglos de los defectos D-10 a D-25, D-27,
D-28 y D-30 a D-32, cada uno con su test.

**Lo que la IA encontró leyendo código y se confirmó antes de registrarlo:** al armar la matriz, un
subagente marcó 4 sospechas. Dos se reprodujeron por HTTP y son defectos (D-27, D-28); una era una
decisión de diseño ya escrita en D-24; la otra no se pudo reproducir y quedó como observación en la
matriz, no como defecto.

**Casos donde la IA se equivocó y cómo se detectó:**

| Qué hizo mal | Cómo se detectó | Qué se hizo |
|---|---|---|
| Dos tests escritos por la IA **fijaban un bug como si fuera correcto**: uno esperaba que un cliente pudiera pasar a AUDITOR cambiándole el rol, y otro que una bici EN_REPARACION se pudiera trasladar | Al revisar las reglas de negocio de los módulos contra las historias (un cliente tiene contraseña de 8 caracteres, el personal de 12; una bici en el taller tiene una orden abierta) | Se registraron D-21 y D-22, se arregló el código y se cambiaron esos dos tests. Lección: un test generado a partir del código describe lo que el código **hace**, no lo que **debería** hacer |
| El mensaje de un commit decía "4 CVE críticas y 80 altas" en la imagen del front | Releyendo el reporte de Trivy antes de cerrar el commit: eran 3 y 77 | Se corrigió el mensaje |
| El primer borrador del informe de seguridad afirmaba que el refresh token es "rotativo" y que el contenedor del front corre sin root | Verificando cada afirmación contra el código (`AuthService.refresh`) y el `Dockerfile` del front | Se sacaron las dos afirmaciones del informe |
| Las historias de usuario (borrador de la IA) decían cosas que la app no hace: estados que no existen (una bici nueva "queda EN_ALMACEN", un viaje "FINALIZADO"), 409 donde la app da 403, "pagar desbloquea" | La matriz de trazabilidad cruzó cada criterio con su test y con el código | Se corrigió el texto de 19 criterios ([matriz-trazabilidad.md](matriz-trazabilidad.md), "Cambios al texto") |
| La colección de Postman esperaba 409 al confirmar dos veces un pago, y un campo `estado` en el viaje | La primera corrida con Newman: 200 y `undefined`. El código explica que la confirmación es idempotente a propósito (un webhook repetido no puede activar dos planes) y que el viaje se cierra con `fechaFin` | Se corrigió la colección, no la app, y se agregó un pedido que verifica que hay un solo plan activo |
| Un número de cobertura de la guía de defensa comparaba la capa de negocio de hoy con un filtro de paquetes distinto al del valor inicial | Recalculando los dos desde el `jacoco.csv` con el mismo filtro que usa el `pom.xml` | Se corrigió el número |
| El primer arreglo de D-31 (pasar las fuentes del panel a `@fontsource`) no alcanzaba | El test de Lighthouse siguió en rojo: Vite metía en línea, como `data:`, los subconjuntos de menos de 4 KB, y la CSP también los bloqueaba (21 violaciones por pantalla) | Se agregó la regla en `vite.config.ts` y se volvió a correr hasta verde |
| La primera versión de la auditoría de Lighthouse corría en modo serial: con el primer grupo en rojo, los otros dos se salteaban y la evidencia del "antes" quedaba incompleta | La salida decía "1 failed" y nada más | Se sacó el modo serial y cada grupo guarda sus resultados en un archivo; se repitió la corrida contra el build anterior |
| En la evidencia de SonarQube, la mantenibilidad de la primera pasada se puso de memoria y el Quality Gate quedó sin valor | Contrastando con el historial de medidas del servidor (`/api/measures/search_history`) antes del commit | La mantenibilidad era A, como se había puesto; el gate también aprobaba en la primera pasada, porque solo mira el código nuevo. Se dejó escrito, para que no parezca que el gate detectó algo |
| El script de seguridad (de la clase 11) daba falso NO CUMPLE en SEC-09 | La corrida marcó hashes "fuera de formato"; mirando la base, todos eran `{bcrypt}` + BCrypt válido | Se corrigió la expresión regular del script, no la app |

**Descartado:** la alerta High de SQL Injection de ZAP (lo propuso la herramienta, no la IA, pero la IA
no la aceptó ni la descartó sin pruebas: la reprodujo a mano y mostró que la condición verdadera y la
falsa dan la misma respuesta).

### Cómo se verificó en general

- **Nada se da por cumplido sin evidencia ejecutada.** Cada número de los informes sale de una corrida
  guardada en el repo (`carga/resultados/`, `seguridad/evidencias/`, `postman/resultados/`) o del CI.
- **Tests que fallan cuando tienen que fallar:** PIT para los services, y la prueba "sin el arreglo"
  para cada test que encontró un bug.
- **Estabilidad:** 3 corridas seguidas iguales del backend y de los E2E.
- **Revisión humana:** los commits son de a uno por punto, con un mensaje que explica qué y por qué,
  para poder revisarlos uno por uno.

## 2. Plan: IA por usar

| Herramienta | Objetivo medible | Riesgo que controla |
|---|---|---|
| Claude Code + PIT en el CI, de a un módulo por PR | Mutation score de 60 % o más en cada módulo que cambia | Tests generados que pasan pero no verifican nada |
| Revisión de cada PR con IA (`/code-review`) antes de mergear | 0 defectos Mayores que lleguen a `main` sin un test que los cubra | Reglas de negocio que se rompen al agregar un módulo (como D-22 y D-23) |
| Generación de casos negativos desde el contrato OpenAPI (Newman o Schemathesis) | Toda operación de `/api/docs` con al menos un caso negativo automatizado | Errores 500 con datos inválidos (como D-25) |

En los tres casos, lo que genere la IA entra solo después de correr y con un integrante que lo revise.

## 3. Funcionalidad de IA en el sistema

La app tiene un asistente para soporte: sugiere un borrador de respuesta al admin que atiende un ticket,
detrás de `GatewayIA` (timeout, filtro de datos personales y "sin sugerencia" si el proveedor no
responde). Lo hizo la Parte A; sus pruebas son `GatewayIATest`, `ClaudeProveedorTest` y
`SugerenciaServiceTest` (inyección de instrucciones, datos de otro usuario, proveedor caído o lento), y
la historia HU-14 en [historias-de-usuario.md](historias-de-usuario.md). `SugerenciaEnVivoTest` prueba
contra la API real y solo corre con una clave cargada (en el CI queda salteado).

## 4. Parte A (completa Agustín Pulido)

*Herramienta y versión, para qué se usó, un prompt representativo, qué se aceptó, qué se corrigió o
descartó y cómo se verificó.*

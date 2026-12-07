# Para la defensa

Guía de estudio de la Parte B: qué prueba cada cosa, cómo mostrar que los tests sirven y las preguntas
más probables. La cátedra puede **romper código en vivo** y esperar que algún test falle: cada módulo
tiene abajo un ejemplo concreto.

## Cómo mostrar que un test sirve (en vivo)

1. Abrir el service, cambiar un `<` por `<=` o borrar una línea de una regla.
2. Correr solo los tests del módulo: `./mvnw test -Dtest='MovimientoBicisServiceTest'`.
3. Ver el test que falla y leer su nombre: dice la regla que se rompió.
4. Deshacer el cambio (`git checkout -- <archivo>`).

PIT hace lo mismo automáticamente con miles de cambios ("mutantes"): el *mutation score* es el
porcentaje de mutantes que algún test detecta. Comando por módulo:

```
./mvnw test-compile org.pitest:pitest-maven:mutationCoverage "-DtargetClasses=com.mediconecta.modulos.cupon.service.*" "-DtargetTests=com.mediconecta.modulos.cupon.*"
```

## Por punto

### README (12)

- Se probó desde un clon limpio, sin `.env` y sin caché de build: el build tardó 49 s y la app respondió
  a poco más de 1 minuto (con las imágenes base ya descargadas). Evidencia:
  `docs/testing/evidencias/ejecucion/clon-limpio.txt`.
- **Pregunta:** "¿Y si el puerto 80 está ocupado?" → `PUERTO_WEB=8081 docker compose up --build`.

### CI (13), gitleaks (11), Sonar (14)

- `.github/workflows/ci.yml` corre en cada push, PR y tag: backend con cobertura, Sonar, front (lint
  sin avisos y build), gitleaks sobre todo el historial, Trivy sobre el `.jar` y npm, y los E2E contra
  la app levantada con el mismo `docker compose up --build` que usa el docente.
- **Pregunta:** "¿Qué pasa si alguien sube una clave?" → gitleaks corta el build. Las 3 excepciones de
  `.gitleaks.toml` son falsos positivos revisados uno por uno (ver informe de seguridad §5).
- **Pregunta:** "¿Por qué Trivy escanea el jar y no el `pom.xml`?" → el jar trae las versiones que de
  verdad se ejecutan, incluidas las transitivas, y no hace falta consultar Maven Central (que corta con 429).

### Estados de la bicicleta (23)

- `TransicionesBicicletaTest`: los 16 pares de estados por HTTP; 12 inválidos dan 409 y la bici no
  cambia. Los inválidos **se generan solos**: todos los pares del enum menos los permitidos. Si mañana
  se agrega un estado, entra como inválido hasta que alguien lo permita a propósito.
- **Mutación:** borrar el `if (!ESTADOS_EDITABLES_EN_ALMACEN.contains(nuevoEstado))` en
  `BicicletaService.cambiarEstadoEnAlmacen` → fallan los 4 casos hacia DISPONIBLE y EN_VIAJE.
- **Pregunta:** "¿Por qué 409 y no 400?" → el pedido está bien formado; lo que choca es el estado
  actual del recurso. 400 es para pedidos mal armados (D-16).

### Cobertura y mutation (24, 25)

- 869 tests, 3 corridas seguidas iguales (1 salteado: `SugerenciaEnVivoTest`, que necesita una clave de IA).
- Capa de negocio (`modulos/*/service`): **96,3 % de líneas y 90,5 % de ramas** (al empezar: 67,0 % y
  55,4 %). Todo el backend: 90,1 % y 79,2 % (al empezar: 70,4 % y 54,7 %). Meta: 80 % y 70 %. El CI
  corta si baja de lo que fija el `pom.xml`.
- Mutation (PIT): **87,7 %** de 1.497 mutantes detectados (meta 60 %); los módulos de la Parte B, 90,2 %.
  `auth` no tenía tests propios y daba 2 de 8: con `AuthServiceTest` da 8 de 8.
- **Pregunta:** "¿Qué es el *test strength*?" → el porcentaje de mutantes detectados entre los que algún
  test ejecuta (92,5 %). El *mutation score* cuenta también los que ningún test toca.
- Los tests de los services usan Mockito (rápidos, sin base). Donde la lógica está en la consulta
  (filtros con Specifications o JPQL) se usa una base H2 propia por clase, para no depender del orden.

### E2E (27)

- 5 escenarios en Playwright (`e2e/tests/`): registro e ingreso, contratar y pagar, sacar y devolver
  una bici, ticket que toma un admin, admin crea una estación. Cada corrida crea sus datos por la API.
- Encontró D-14 (labels sin asociar): el test busca los campos por su label, como un lector de pantalla.
- **Pregunta:** "¿Por qué crear los datos por la API y no por la UI?" → la UI se prueba en el paso
  que importa; preparar datos por la UI hace los tests lentos y frágiles.

### Responsive (38)

- `e2e/responsive/pantallas.spec.ts` abre 15 pantallas (públicas, cliente y panel) a 360, 768 y
  1280 px y comprueba que ninguna se desplace a lo ancho. Si una falla, nombra el elemento que se sale.
- Encontró D-29: a 360 y a 1280 px (no a 768) el mapa de calor de `/admin/reportes/operacion` ensanchaba la página.
  Cada celda tiene un texto oculto para lectores de pantalla (`.sr-only`, `position: absolute`); como
  el contenedor con scroll no estaba posicionado, esos textos escapaban del recorte. Se arregló con
  `position: relative` en `.mapa-calor-scroll`. Antes: 2 de 9 fallaban; después: 9 de 9.
- Lighthouse no se llegó a correr.
- **Pregunta:** "¿Por qué no alcanza con mirar la pantalla?" → el texto oculto no se ve: la página
  solo tenía una barra de scroll horizontal. El test mide el ancho real del documento.

### Carga (29)

- k6, 50 usuarios, 5 minutos, sobre login, estaciones, sacar y devolver la bici. Cada usuario tiene
  su bici y su anclaje: un 409 sería un error real, no del script.
- Resultado: p95 149,8 ms (meta 500), 0 errores en 19.623 pedidos, sobre la app levantada desde un clon limpio.
- **Pregunta:** "¿Por qué el login es el más lento?" → BCrypt es lento a propósito (cuesta lo mismo
  para un atacante que prueba claves).

### Seguridad (30, 31, 32, 46)

- SEC-01 a SEC-12 por HTTP contra la app en Docker (re-corrido sobre el build final): 83 de 84 checks. El que falta es la consola de
  ActiveMQ de desarrollo (D-20, aceptado: solo escucha en 127.0.0.1).
- ZAP encontró D-25 (500 con pedidos mal armados). El High de SQL Injection es falso positivo:
  `bash seguridad/reproducir-sqli-zap.sh` muestra que la condición verdadera y la falsa responden igual.
- **Pregunta:** "¿Cómo saben que es falso positivo?" → si hubiera inyección, `AND '1'='1'` y
  `AND '1'='2'` devolverían cosas distintas. Devuelven el mismo 400 de validación, y las consultas son
  de Spring Data con parámetros.
- **Pregunta:** "¿Por qué `style-src 'unsafe-inline'`?" → Google Maps inserta estilos en línea. Los
  scripts en línea siguen prohibidos, que es lo que permitiría un XSS.

### Postman y contrato (35, 37)

- `bash postman/correr.sh`: 38 pedidos con el flujo completo y sus casos negativos, 135 verificaciones,
  0 fallas. Un script común valida **cada** respuesta exitosa contra el esquema publicado en `/api/docs`
  y cada error contra Problem Details.
- Hallazgo (D-26, Parte A): el contrato documenta 200 en las altas que responden 201, y no marca como
  opcionales los campos que vuelven en `null`. Un cliente generado desde el contrato los rechazaría.
- **Pregunta:** "¿Por qué el segundo `confirmar` del mismo pago da 200 y no 409?" → es idempotente a
  propósito: un webhook repetido de Mercado Pago no puede activar dos planes. La colección verifica que
  queda un solo plan activo.

### Historias, casos y matriz (40, 42, 43)

- 18 historias, 76 criterios en Gherkin, 104 casos (74 % negativos o de borde). La matriz cruza cada
  criterio con sus casos, sus tests y el resultado: pasan los 76.
- Dos fallaban por defectos de la Parte A: HU-13.6 (D-27, dos admins toman el mismo ticket a la vez y
  los dos reciben 200) y HU-05.3 (D-28, un pago inexistente daba 404 y uno ajeno 403). Primero se
  registraron sin tocar ese código (regla 4); después el grupo decidió arreglarlos, cada uno en su
  commit y con un test que falla sin el arreglo. Hay que avisarle al responsable de la Parte A.
- **Pregunta:** "¿Cómo encontraron D-27 si los tests pasaban?" → al cruzar la historia con el código:
  `TicketService.tomar` leía y escribía sin bloqueo. Los tests tomaban el ticket de a uno; el script
  manda las dos tomas en paralelo.
- **Pregunta:** "¿Cómo se prueba una carrera sin que dependa de la suerte?" → `TomarTicketConcurrenteTest`
  usa dos transacciones reales contra H2 y deja abierta la del admin A hasta que B termina. Sin el
  arreglo, B lee ABIERTO antes del commit de A: `[200, 200]`. Con el arreglo, B queda esperando el
  bloqueo de A y después ve el ticket tomado: `[200, 409]`.
- **Pregunta:** "¿Por qué un bloqueo y no `@Version`?" → `@Version` necesita una columna nueva en la
  tabla. El bloqueo (`SELECT ... FOR UPDATE`) es el mismo patrón que ya usan pagos y usuarios
  (`findByIdParaActualizar`), y el que llega segundo recibe un 409 claro en vez de un error de versión.
- **Pregunta:** "¿Por qué 403 y no 404 para un pago que no existe?" → HU-05.3 pide la misma respuesta
  que para un pago ajeno, como ya hacen los usuarios. Si fueran distintas, un cliente podría ir probando
  ids y saber cuáles existen. El admin sigue recibiendo 404, porque puede ver cualquier pago.
- **Pregunta:** "¿Cambiaron historias para que pasen?" → se corrigió el texto de 19 criterios que decían
  algo que la app no hace (estados inexistentes, un 409 que es 403), siempre con el código y un test que
  lo confirman. Los dos que la app no cumplía no se tocaron: se arregló la app.

## Por módulo (tests nuevos de la Parte B)

| Módulo | Qué verifican | Mutación que los hace fallar |
|---|---|---|
| admin | Acciones directas (anclaje o almacén, solo pagos PENDIENTE, referencia `MANUAL-ADMIN-id`, umbral de 3 strikes), buscador (mínimo 2 letras), fichas 360, filtros de las tablas contra H2, permisos (AUDITOR consulta, ADMIN actúa) | En `anularStrike`, `activos < STRIKES_PARA_BLOQUEAR` → `<=`: falla `anularDesbloqueaSoloSiElUsuarioQuedaPorDebajoDelUmbral` |
| auditoría | Qué se guarda, recorte a 600/300 caracteres, filtros vacíos = sin filtro, paginado entre 1 y 200, consulta JPQL real | En `vacioANull`, dejar solo `valor == null`: fallan los tests de filtros en blanco |
| monitoreo | Contador de usuarios activos: suma, resta, nunca baja de 0, 8 hilos a la vez; foto horaria | Sacar el `Math.max(0, …)` de `decrementar`: el caso 0,0,1 da -1 |
| almacén | La capacidad no baja de las bicis que hay; solo se borra vacío y sin historial | Cambiar `<` por `<=` en el control de capacidad: falla el caso "igual a las bicis adentro" |
| logística | Origen y destino exactamente uno; bici en el origen; docks libres distintos; lote entero o nada; **bici en reparación no se mueve (D-22)**; **capacidad del almacén (D-24)** | Borrar el control de EN_REPARACION: falla `unaBiciEnReparacionNoSeMueveHastaCerrarLaOrden` |
| flota | Alta DESACTIVADA en el almacén, código único, renombre, baja, cambio manual, **almacén lleno (D-24)**, **orden abierta (D-23)** | `>=` → `>` en la capacidad: falla `enUnAlmacenLlenoNoEntraUnaBiciNueva` |
| mantenimiento | Abrir saca la bici del dock y la deja EN_REPARACION; 409 en viaje o con orden abierta; cerrar la deja DESACTIVADA; service preventivo a los 50 viajes (49 no) | Cambiar `>= 50` por `> 50`: falla el caso de 50 viajes |
| operación | Rebalanceo (límites 0,70 y 0,30, solo bicis DISPONIBLES, sin sugerir dos veces la misma bici), inventario, 5 inconsistencias con severidad | Cambiar el 0,70 por 0,71: falla el caso límite de estación LLENA |
| soporte | 404/403 de ticket, viaje, strike y pago; cerrar viaje en almacén; corregir viaje con strike saldado o anulado; límite de 3 strikes | Sacar la verificación de dueño: fallan los 403 |
| membresías | Historial de precios, contratar con cupón, pago pendiente único, cancelar solo lo propio, vencimientos y avisos sin repetir | Quitar el control "ya tiene un pago de plan pendiente": falla `conUnPagoDePlanPendienteNoSePuedeContratarOtroPlan` |
| auth | Email normalizado, login fallido siempre con el mismo 401 (no dice si falló el email, la clave o si la cuenta está bloqueada), refresh que rechaza un access token, uno vencido o de otra clave, y usuario desactivado (403). Usa el proveedor de tokens real | En `refresh`, borrar `\|\| !tokenProvider.esRefreshToken(refreshToken)`: falla `unAccessTokenNoSirveComoRefresh` |
| usuarios | Contraseña fuerte del personal (12 caracteres, letras y números), superadmin intocable, **cliente no pasa al panel cambiando el rol (D-21)**, bloqueos | Borrar la regla nueva de `actualizar`: fallan los 4 casos de `unClienteNoPasaAlPanelCambiandoleElRol` |
| cupones | Vigencia, topes de uso, porcentaje y monto fijo (nunca más que el precio), ABM | Sacar el tope del monto fijo: falla `elMontoFijoNuncaDescuentaMasQueElPrecio` |
| reportes | Rangos inválidos (400), métricas por área sin dividir por cero, CSV con BOM y fórmulas neutralizadas, permisos | Sacar la neutralización de fórmulas: falla `neutralizaLasFormulasPeroNoLosNumerosNegativos` |

## Preguntas generales probables

- **"¿Qué es un test que no verifica nada?"** → uno que pasa aunque se rompa el código: sin `assert`, o
  que solo verifica que se llamó a un método sin mirar el resultado. PIT los delata.
- **"¿Por qué cambiaron dos tests?"** → fijaban un bug como correcto (D-21 y D-22). El test describía lo
  que el código hacía, no lo que la historia pedía. Se cambió el test **y** el código, y el test nuevo
  falla con el código viejo (se probó).
- **"¿Cómo usaron la IA?"** → ver [declaracion-ia.md](declaracion-ia.md): qué se aceptó, qué se corrigió
  y cómo se verificó cada cosa.
- **"¿Qué defecto les dolió más?"** → D-11: la app no levantaba en Mac con Apple Silicon; era
  eliminatorio (G1). Ver [lecciones-aprendidas.md](lecciones-aprendidas.md).

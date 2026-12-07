# Registro de defectos

PeopleBikes · Grupo 3 · Entrega final 07/12/2026

Todo defecto encontrado durante las pruebas, con su severidad, cómo se encontró y qué lo cerró.
La severidad sigue la tabla del [plan de pruebas](plan-de-pruebas.md#9-severidad-de-los-defectos).
Cada defecto cerrado tiene un test que falla sin el arreglo y pasa con él; ese test es la
evidencia. Los ids de Jira se completan al cargar cada defecto en el tablero del equipo.

## Resumen

| | Bloqueante | Crítica | Mayor | Menor | Total |
|---|---|---|---|---|---|
| Encontrados | 1 | 3 | 13 | 16 | 33 |
| Cerrados | 1 | 3 | 13 | 14 | 31 |
| **Abiertos** | **0** | **0** | **0** | **2** | **2** |

**Criterio de salida** (0 Bloqueantes, 0 Críticos, 3 Mayores o menos con workaround): **se cumple**.
Quedan abiertos D-20 (Menor, aceptado) y D-26 (Menor, contrato OpenAPI de la Parte A: se registró
sin tocar su código y hay que avisarle a su responsable). D-27 y D-28 también eran de la Parte A; el
grupo decidió arreglarlos en esta entrega, en commits aparte (ver abajo). D-30 lo encontró el análisis
estático (SonarQube local) en la Parte B: ningún test lo había visto. D-31 y D-32 los encontró Lighthouse.
D-33, de la Parte A, lo encontró SonarCloud en el CI y se arregló en un commit aparte.

## Tabla

| Id | Jira | Severidad | Prioridad | Módulo (parte) | Defecto | Cómo se encontró | Estado | Cierre |
|---|---|---|---|---|---|---|---|---|
| D-01 | | Crítica | Alta | Mensajería (A) | Con el broker caído, crear un ticket da 500 a los 30 s y el ticket se pierde | Relevamiento previo | Cerrado | 7efdd31 |
| D-02 | | Mayor | Alta | Errores (A) | Los errores salen en 3 formatos distintos, no en Problem Details | Relevamiento previo | Cerrado | 52ce0a4 |
| D-03 | | Mayor | Alta | Pagos (A) | El timeout de Mercado Pago es de 15 s (se pide 5 s con fallback) | Relevamiento previo | Cerrado | 34ea58d |
| D-04 | | Mayor | Media | Docker (A) | ActiveMQ sin volumen: `docker compose down` borra los mensajes pendientes | Relevamiento previo | Cerrado | 173430c |
| D-05 | | Mayor | Media | Front (A) | El nginx del front no manda cabeceras de seguridad (CSP, nosniff) | Relevamiento previo | Cerrado | b9b6461 |
| D-06 | | Menor | Baja | Seguridad (A) | `/api/ping` está permitido en `SecurityConfig` pero el endpoint es `/ping`: da 404 | Relevamiento previo | Cerrado | 62c4f39 |
| D-07 | | Menor | Media | Tests (A) | `contextLoads` falla si no hay PostgreSQL levantado | Relevamiento previo | Cerrado | 62c4f39 |
| D-08 | | Menor | Baja | Front (B) | Avisos de lint en el front (4 al principio; el panel nuevo sumó 11) | oxlint | Cerrado | 255152c, ce73e4c |
| D-09 | | Menor | Baja | Mensajería (A) | El tópico `viaje.eventos` está configurado pero nadie publica ni escucha | Relevamiento previo | Cerrado | 7efdd31 |
| D-10 | | Menor | Media | Tests (B) | `ReporteControllerTest` falla según el orden en que corren los tests | Suite completa | Cerrado | 8489c25 |
| D-11 | | **Bloqueante** | Alta | Docker (A) | `docker compose up --build` corta en Mac con Apple Silicon (ARM) | Levantar la app desde cero | Cerrado | 3eaaada |
| D-12 | | Crítica | Alta | Backend (A) | 21 CVE en las dependencias del backend (7 críticas, 14 altas) | Trivy | Cerrado | e6b84cd, 3eaaada |
| D-13 | | Crítica | Alta | Front (B) | 80 CVE en la imagen del front (3 críticas, 77 altas) y 3 altas en npm | Trivy | Cerrado | 1b14e1b |
| D-14 | | Mayor | Media | Front (B) | Los labels de los formularios no están asociados a su campo: el lector de pantalla no los anuncia | E2E (escenario 5) | Cerrado | 0474f08 |
| D-15 | | Menor | Baja | Front (B) | La hoja de Google Fonts se carga sin Subresource Integrity; faltan COOP y CORP | ZAP baseline | Cerrado | 38d8c68 |
| D-16 | | Menor | Baja | Flota (B) | Pedir a mano un estado no permitido para una bici del almacén da 400 en vez de 409 | Test parametrizado de transiciones | Cerrado | 775649d |
| D-17 | | Mayor | Media | Mantenimiento (B) | Abrir una orden de taller para una bici sin anclaje ni almacén da 500 | Tests del módulo | Cerrado | 7150125 |
| D-18 | | Menor | Baja | Errores (A) | Parte de los errores sale sin el campo `type` de Problem Details | Pruebas de seguridad (SEC-06) | Cerrado | 55b060f |
| D-19 | | Menor | Baja | Admin (B) | El buscador del panel muestra dos veces el pago buscado por su número | Tests del módulo | Cerrado | a9a686f |
| D-20 | | Menor | Baja | Docker (A) | La consola de ActiveMQ del compose de desarrollo acepta `admin`/`admin` | Pruebas de seguridad (SEC-08) | **Abierto (aceptado)** | — |
| D-21 | | Mayor | Alta | Usuarios (B) | Un cliente pasa a personal del panel (incluso ADMIN) cambiándole el rol, con su contraseña de 8 caracteres | Tests del módulo | Cerrado | 6f14b12 |
| D-22 | | Mayor | Media | Logística (B) | Una bici EN_REPARACION se puede trasladar con su orden de taller abierta | Tests del módulo | Cerrado | 6f14b12 |
| D-23 | | Mayor | Media | Flota (B) | Una bici con orden de taller abierta se puede pasar a DESACTIVADA a mano y la orden queda abierta para siempre | Tests del módulo | Cerrado | 6f14b12 |
| D-24 | | Mayor | Media | Flota y logística (B) | Un almacén recibe bicis por encima de su capacidad (alta y traslado) | Tests del módulo almacén | Cerrado | 6f14b12 |
| D-25 | | Mayor | Media | Errores (A) | Un pedido mal armado (multipart roto, `?=` en la URL) da 500 en vez de 400 | ZAP, escaneo activo de la API | Cerrado | ea85998 |
| D-26 | | Menor | Baja | Contrato OpenAPI (A) | `/api/docs` documenta 200 en las altas que responden 201, y no marca como opcionales los campos que vuelven en `null` | Postman + Newman, validación de contrato | **Abierto** (Parte A) | — |
| D-27 | | Mayor | Media | Tickets (A) | Dos admins que toman el mismo ticket a la vez reciben 200 los dos; el ticket queda asignado a uno solo | Matriz de trazabilidad (HU-13.3), reproducido por HTTP | Cerrado (Parte A) | 3db8d42 |
| D-28 | | Menor | Baja | Pagos (A) | Un cliente puede saber qué ids de pago existen: el pago de otro da 403 y uno inexistente da 404 | Matriz de trazabilidad (HU-05.3), reproducido por HTTP | Cerrado (Parte A) | 95e343d |
| D-29 | | Menor | Baja | Front (B) | En `/admin/reportes/operacion` la página entera se desplaza a lo ancho (a 360 px mide 563 px) | Chequeo responsive (punto 38) | Cerrado | 7d0ac08 |
| D-30 | | Mayor | Media | Membresía (B) | El proceso automático de vencimientos no guardaba nada: cada hora repetía los avisos "venció tu plan" y "tu plan vence", y el plan vencido seguía ACTIVA | SonarQube local (`java:S2229`, BLOCKER) | Cerrado | 9a912ee |
| D-31 | | Menor | Baja | Front (B) | El panel se ve con la fuente del sistema: la CSP bloquea Manrope y JetBrains Mono, que el tema del panel pedía a Google Fonts, y deja un error en la consola de cada pantalla | Lighthouse (buenas prácticas) | Cerrado | 14eeca9, 57488f3 |
| D-32 | | Menor | Baja | Front (B) | Con el sistema en modo claro, la leyenda de los gráficos del panel (que es siempre oscuro) queda con contraste de 2,7 a 3,3; se pide 4,5 | Lighthouse (accesibilidad) | Cerrado | 4e7c336 |
| D-33 | | Menor | Baja | Pagos (A) | El webhook de Mercado Pago, que es público, escribe en el log el id del pago tal como llega: con un salto de línea se puede inventar una línea del log ("pago confirmado") | SonarCloud (`javasecurity:S5145`, taint analysis) | Cerrado (Parte A) | bc02388 |

(A) y (B): parte del trabajo a la que pertenece el código. Los de la Parte A que se arreglaron en
la Parte B (D-18, D-25 en `GlobalExceptionHandler`, D-11 en el `Dockerfile`, D-12 en el `pom.xml`,
D-27 en `TicketService` y `TicketRepository`, D-28 en `PagoService`, D-33 en `MercadoPagoController` y
`MercadoPagoService`) hay que avisárselos al
responsable de la Parte A, que puede aceptarlos o revertirlos. Cada uno está en su propio commit.

## Detalle de los defectos de esta entrega

Los D-01 a D-09 salieron del relevamiento previo a esta entrega y se cerraron en la Parte A (están en
`FALTANTES-ENTREGA-FINAL.md` §9, con pasos y workaround). Los que siguen se encontraron al ejecutar este plan.

### D-10 · `ReporteControllerTest` depende del orden de ejecución · Menor

- **Pasos:** correr `./mvnw verify` con la suite completa.
- **Esperado:** el test "base vacía da totales en cero" pasa siempre.
- **Obtenido:** falla si antes corrió un test de la Parte A que crea tickets.
- **Causa raíz:** todos los `@SpringBootTest` comparten la misma base H2 en memoria (`jdbc:h2:mem:mediconecta`).
- **Arreglo:** el test usa su propia base (`jdbc:h2:mem:reportes`). Los tests nuevos de la Parte B siguen la misma regla.

### D-11 · La app no levanta en Mac con Apple Silicon · Bloqueante

- **Pasos:** `docker compose up --build` en una Mac M1/M2/M3.
- **Esperado:** los 6 contenedores quedan *healthy*.
- **Obtenido:** el build del backend corta con `no match for platform in manifest`.
- **Causa raíz:** la imagen base `eclipse-temurin:17-jre-alpine` solo existe para amd64.
- **Arreglo:** `eclipse-temurin:17-jre-noble` (multiplataforma). Afecta la condición G1 (la app tiene que levantar en la PC del docente).

### D-12 y D-13 · CVE críticas y altas en las dependencias · Crítica

- **Pasos:** `bash seguridad/dependencias.sh` (Trivy sobre las imágenes y el lockfile de npm).
- **Esperado:** 0 CVE críticas o altas sin mitigar.
- **Obtenido:** backend 7 críticas y 14 altas (Tomcat, Spring MVC, Jackson, cliente de ActiveMQ, driver de PostgreSQL); imagen del front 3 críticas y 77 altas (nginx 1.27); npm 3 altas (react-router-dom). Evidencia: `seguridad/evidencias/trivy-antes/`.
- **Causa raíz:** versiones fijadas hace meses y sin escaneo automático.
- **Arreglo:** Spring Boot 4.1.0 → 4.1.3, nginx 1.30 con `apk upgrade`, react-router-dom 7.18.7. Trivy corre en el CI y corta el build con una CVE crítica o alta nueva.

### D-14 · Labels de formulario sin asociar · Mayor

- **Pasos:** abrir *Nueva estación* en el panel con un lector de pantalla, o buscar el campo por su label (`getByLabel`).
- **Esperado:** cada campo se anuncia con su nombre.
- **Obtenido:** el label no apunta al campo; Playwright no lo encuentra por su nombre.
- **Causa raíz:** el componente `Field` dibujaba el label sin `htmlFor` y el campo sin `id`.
- **Arreglo:** `Field` genera el id con `useId` y asocia también el texto de ayuda (`aria-describedby`).

### D-16 · Transición manual inválida da 400 · Menor

- **Pasos:** `PATCH /api/bicicletas/{id}/estado` con `DISPONIBLE` para una bici del almacén.
- **Esperado:** 409 (el pedido está bien formado; choca con el estado actual), como el resto de las transiciones inválidas (HU-11.4).
- **Obtenido:** 400.
- **Arreglo:** 409 con el mensaje "transición inválida de X a Y". Lo cubre el test parametrizado `TransicionesBicicletaTest`, que recorre todos los pares de estados.

### D-17 · Orden de taller para una bici "perdida" da 500 · Mayor

- **Pasos:** abrir una orden de reparación para una bici DISPONIBLE sin anclaje ni almacén (la inconsistencia que muestra el tablero de operación).
- **Esperado:** se pide a qué almacén se lleva (400 si falta) y queda ahí EN_REPARACION.
- **Obtenido:** 500 por un `NullPointerException`, y además se ignoraba el almacén del pedido.
- **Arreglo:** `MantenimientoService.abrir` pide el almacén cuando la bici no está en uno.

### D-18 · Errores sin `type` · Menor

- **Pasos:** `node seguridad/tests-seguridad.mjs` (SEC-06).
- **Esperado:** todo error en Problem Details con `type`, `title`, `status`, `detail`, `instance`.
- **Obtenido:** los errores armados por el `GlobalExceptionHandler` salían sin `type` (Spring 7 lo deja en null).
- **Arreglo:** se completa con `about:blank`, que es lo que el RFC 9457 indica para un `type` ausente.

### D-19 · Pago repetido en el buscador del panel · Menor

- **Pasos:** buscar "42" cuando el pago 42 tiene referencia externa `PB-42-…`.
- **Esperado:** el pago aparece una vez.
- **Obtenido:** aparece dos veces (por número y por referencia).
- **Arreglo:** los resultados por referencia descartan el pago ya encontrado por número.

### D-20 · Consola de ActiveMQ con `admin`/`admin` en desarrollo · Menor · Abierto (aceptado)

- **Pasos:** `curl -u admin:admin http://127.0.0.1:8161/admin/`.
- **Esperado:** rechaza la clave por defecto.
- **Obtenido:** la acepta.
- **Por qué queda abierto:** el `docker-compose.yml` de desarrollo es de la Parte A y la consigna pide que levante sin `.env`. El puerto solo escucha en `127.0.0.1` (no se llega desde la red), y en el servidor (`docker-compose.prod.yml`) la clave sale obligatoriamente del `.env`.
- **Workaround:** no exponer el puerto 8161; en el servidor está cubierto.

### D-21 · Cliente pasado a personal con contraseña débil · Mayor

- **Pasos:** como ADMIN, `PUT /api/usuarios/{id}` de un cliente con `"rol": "ADMIN"`.
- **Esperado:** el personal del panel tiene contraseña de 12 caracteres o más con letras y números (la que exige el alta de personal).
- **Obtenido:** el cliente quedaba ADMIN con la contraseña de 8 caracteres del registro.
- **Causa raíz:** la regla de la contraseña fuerte estaba solo en el alta, no en la edición del rol.
- **Arreglo:** 409 "un cliente no pasa a ser personal del panel cambiándole el rol"; el personal se crea con el alta. Test: `UsuarioServiceTest.unClienteNoPasaAlPanelCambiandoleElRol` (4 roles).

### D-22 y D-23 · Bicis en reparación que salen del taller sin cerrar la orden · Mayor

- **Pasos (D-22):** trasladar una bici EN_REPARACION del almacén a una estación.
- **Pasos (D-23):** `PATCH /api/bicicletas/{id}/estado` con `DESACTIVADA` para una bici EN_REPARACION con orden abierta.
- **Esperado:** la bici sale del taller cerrando su orden (que registra resolución y costo).
- **Obtenido:** D-22: quedaba DISPONIBLE en la calle con la orden abierta. D-23: quedaba DESACTIVADA y la orden abierta para siempre.
- **Causa raíz:** el módulo de mantenimiento se agregó después del traslado y del cambio manual de estado, y ninguno de los dos se enteró de las órdenes.
- **Arreglo:** 409 en los dos casos hasta cerrar la orden. Tests: `MovimientoBicisServiceTest.unaBiciEnReparacionNoSeMueveHastaCerrarLaOrden` y `BicicletaServiceTest.unaBiciConSuOrdenDeReparacionAbiertaNoSeDesactivaAMano`.

### D-24 · Almacén por encima de su capacidad · Mayor

- **Pasos:** almacén con capacidad 3 y 2 bicis; trasladarle 2 bicis más, o dar de alta una bici en un almacén lleno.
- **Esperado (HU-12.2):** 409 y no se mueve ninguna.
- **Obtenido:** entraban todas.
- **Causa raíz:** la capacidad del almacén solo se controlaba al editarlo (no se puede bajar por debajo de las bicis que tiene), no al entrar bicis.
- **Arreglo:** el alta y el traslado controlan el lugar antes de mover la primera bici. Quedan sin ese control, a propósito, los tres caminos por los que una bici tiene que quedar en algún almacén sí o sí: abrir una orden de taller (`MantenimientoService.abrir`), cerrar desde soporte un viaje en un almacén (`ViajeService.cerrarEnAlmacen`) y devolver al almacén una bici perdida desde Operación (`OperacionFlotaService.biciAAlmacen`). Un taller no deja una bici averiada en la calle. Tests: `MovimientoBicisServiceTest.unLoteQueNoEntraEnElAlmacenDestinoNoMueveNinguna`, `BicicletaServiceTest.enUnAlmacenLlenoNoEntraUnaBiciNueva` y sus casos de borde.

### D-25 · Pedido mal armado da 500 · Mayor

- **Pasos:** `GET /api/tickets?=` con un token válido, o `POST /api/migraciones` con un multipart roto.
- **Esperado:** 400 en Problem Details.
- **Obtenido:** 500 "error interno" y un stack trace en el log por cada pedido (164 en un escaneo).
- **Causa raíz:** `MultipartException` (Spring) e `InvalidParameterException` (Tomcat) no tenían manejador y caían en el genérico de 500.
- **Arreglo:** manejador para las dos que responde 400; el archivo demasiado grande sigue en 413. Test: `PedidoMalArmadoTest`.
- **Por qué Mayor:** un cliente puede llenar el log de errores a voluntad y disparar alertas falsas de "error interno".

### D-26 · El contrato publicado no coincide con las respuestas · Menor · Abierto

- **Pasos:** `bash postman/correr.sh`. La colección valida cada respuesta exitosa contra el esquema de `/api/docs`.
- **Esperado:** el contrato documenta los códigos y los tipos que la API devuelve de verdad.
- **Obtenido:** en una corrida, 11 respuestas 201 de altas (`POST /api/estaciones`, `/api/bicicletas`, `/api/auth/register`, `/api/viajes/iniciar`, entre otras) que el contrato documenta como 200, y 16 respuestas con campos en `null` (`dni`, `telefono`, `fechaFin`, `anclajeDestinoId`, `viajeId`…) que el esquema da como `string` o `integer` sin permitir `null`. Salida en `postman/resultados/salida.txt` (líneas `contrato:`).
- **Causa raíz:** springdoc documenta 200 por defecto si el método no lo declara, y en OpenAPI 3.1 un campo que puede venir `null` tiene que decirlo en su tipo.
- **Impacto:** un cliente generado a partir del contrato (OpenAPI Generator, por ejemplo) rechazaría respuestas correctas. La app y el front no se ven afectados.
- **Workaround:** la colección acepta `null` en los campos opcionales y deja cada desvío en el log; todo valor presente se sigue validando contra su tipo.
- **Arreglo propuesto (Parte A):** `@ApiResponse(responseCode = "201")` en las altas y un `OpenApiCustomizer` que marque como nullable los campos no requeridos.

### D-27 · Dos admins toman el mismo ticket · Mayor · Cerrado

- **Pasos:** un cliente abre un ticket; dos admins mandan `PATCH /api/tickets/{id}/tomar` al mismo tiempo. Script: `docs/testing/evidencias/defectos/D-27-dos-admins-toman-el-mismo-ticket.sh`.
- **Esperado (HU-13.3):** uno lo toma y el otro recibe 409 "el ticket ya fue tomado".
- **Obtenido:** en 19 de 20 intentos los dos recibieron 200, y cada respuesta decía que el ticket era suyo. El ticket queda asignado a uno solo (el último que escribe); el otro cree que lo tiene y después no puede usar el chat (403). Salida en `D-27-salida.txt`.
- **Causa raíz:** `TicketService.tomar` lee el ticket, controla que esté ABIERTO y lo asigna, sin bloqueo ni versión (`Ticket` no tiene `@Version`). Las dos lecturas ven ABIERTO.
- **Por qué no lo vieron los tests:** `TicketServiceTest` prueba la toma de a una; el caso "otro admin ya lo tomó" es secuencial.
- **Workaround (mientras estuvo abierto):** el admin que no quedó asignado no ve el ticket en "Asignados" y el chat le da 403; vuelve a la lista de abiertos.
- **Arreglo (3db8d42, código de la Parte A):** `TicketService.tomar` lee el ticket con `SELECT ... FOR UPDATE` (`TicketRepository.findByIdParaActualizar`, el mismo patrón que pagos y usuarios). El segundo admin espera a que el primero termine, lo ve EN_CHAT y recibe 409. Se eligió el bloqueo y no `@Version` porque `@Version` necesita una columna nueva en la tabla.
- **Test:** `TomarTicketConcurrenteTest`: dos transacciones reales contra H2; la de A queda abierta hasta que B termina. Antes del arreglo daba `[200, 200]` (`D-27-test-antes-del-arreglo.txt`); después, `[200, 409]` y el ticket queda solo en A. En `TicketServiceTest` (Parte A) los dos tests de tomar pasaron a stubbear `findByIdParaActualizar` en vez de `findById`, porque cambió el método que se llama; lo que comprueban no cambió.

### D-28 · Se puede saber qué ids de pago existen · Menor · Cerrado

- **Pasos:** el cliente B pide `GET /api/pagos/{id}` de un pago del cliente A, y de un id que no existe. Script: `docs/testing/evidencias/defectos/D-28-ids-de-pago-ajenos.sh`.
- **Esperado (HU-05.3):** la misma respuesta en los dos casos, como ya hace `UsuarioService` con los usuarios (evalúa el permiso antes de buscar y da 403 en los dos).
- **Obtenido:** 403 para el pago ajeno y 404 para el inexistente, en `GET /api/pagos/{id}` y en `POST /api/pagos/{id}/confirmar`. Salida en `D-28-salida.txt`.
- **Causa raíz:** `PagoService.buscarConPermiso` busca el pago (404 si no está) y recién después controla de quién es (403).
- **Impacto:** bajo: se sabe que un id existe, no de quién es ni su monto (SEC-04 confirma que no se ven datos ajenos). Los ids son correlativos.
- **Arreglo (95e343d, código de la Parte A):** a quien no es admin, `PagoService.buscarConPermiso` le responde a un id inexistente con el mismo 403 y el mismo motivo que a un pago ajeno, en ver, confirmar, rechazar e iniciar el checkout. El admin y la pasarela siguen recibiendo 404.
- **Test:** `PagoServiceTest#aUnClienteUnPagoInexistenteLeRespondeLoMismoQueUnoAjeno` (antes del arreglo: `expected 403 but was 404`, en `D-28-test-antes-del-arreglo.txt`), `#aUnAdminUnPagoInexistenteLeDa404` y `#laPasarelaConfirmandoUnPagoInexistenteRecibe404`. Reemplazan a `unPagoInexistenteDa404` (Parte A), que le pedía 404 a un cliente: lo contrario de HU-05.3.

### D-29 · La página de reportes se desborda a lo ancho · Menor

- **Pasos:** abrir `/admin/reportes/operacion` con la ventana a 360 px (o a 1280 px). `cd e2e && npx playwright test -c responsive.config.ts`.
- **Esperado:** la página no se desplaza a lo ancho; el mapa de calor tiene su propio scroll.
- **Obtenido:** la página medía 563 px a 360 px de ventana, y 8 px de más a 1280 px.
- **Causa raíz:** cada celda del mapa de calor trae un texto para lectores de pantalla (`.sr-only`, `position: absolute`). El contenedor con scroll no estaba posicionado, así que esos textos se ubicaban respecto de un ancestro de afuera y escapaban de su recorte.
- **Arreglo:** `position: relative` en `.mapa-calor-scroll`. Test: `e2e/responsive/pantallas.spec.ts` (2 de 9 fallaban antes del arreglo; 9 de 9 después).

### D-30 · El proceso de vencimientos repetía los avisos cada hora · Mayor · Cerrado

- **Cómo se encontró:** SonarQube local, regla `java:S2229` (BLOCKER, "el `@Transactional` de `procesar()` es incompatible con el de este método"), sobre `VencimientoSuscripcionService.programado()`.
- **Pasos:** una suscripción ACTIVA con `fechaFin` vencida (u otra que vence en dos días); dejar que el proceso programado corra dos veces, como dos horas seguidas. Lo reproduce `VencimientoProgramadoTest`.
- **Esperado (HU-15.1, CP-083):** la suscripción pasa a VENCIDA y se avisa una sola vez; en la segunda pasada no se avisa de nuevo.
- **Obtenido:** dos notificaciones PLAN_VENCIDO (y dos PLAN_POR_VENCER para la que está por vencer). La segunda pasada volvió a encontrar la suscripción, o sea que seguía ACTIVA: la consulta `vencidasAl` solo trae las ACTIVA. Salida en `D-30-test-antes-del-arreglo.txt`.
- **Causa raíz:** el método `@Scheduled programado()` estaba en el mismo service y llamaba a `procesar()` directamente. Una llamada dentro de la misma clase no pasa por el proxy de Spring, así que el `@Transactional` de `procesar()` no se aplicaba: `vencer()` y la marca del aviso quedaban en entidades sueltas que no se guardaban. Las notificaciones sí se guardaban, porque las graba su propio repositorio.
- **Por qué no lo vieron los tests:** `VencimientoSuscripcionServiceTest` es unitario, con los repositorios mockeados: ahí no hay transacción ni consulta real. La matriz ya tenía anotada esa parte de HU-15.1 como "sin test". El botón del panel (`VencimientoController`) sí funcionaba, porque llama a `procesar()` a través del proxy.
- **Impacto:** cada hora, los mismos avisos a cada cliente con el plan vencido o por vencer, y el plan vencido figuraba ACTIVA hasta que un admin corriera el proceso a mano. No dejaba viajar con un plan vencido: el plan vigente se busca también por fecha (`SuscripcionUsuarioRepository`).
- **Arreglo (9a912ee):** el `@Scheduled` pasó a una clase aparte, `VencimientoSuscripcionJob`, que llama a `procesar()` a través del proxy.
- **Test:** `VencimientoProgramadoTest` (2 tests): base H2 real, sin transacción en el test (como el scheduler), dos pasadas seguidas del job. Antes del arreglo fallaban los dos (`[PLAN_VENCIDO, PLAN_VENCIDO]`, `[PLAN_POR_VENCER, PLAN_POR_VENCER]`); después, un solo aviso, la suscripción VENCIDA y la marca del aviso guardada. Los tests del job en `VencimientoSuscripcionServiceTest` pasaron a llamar al job.

### D-31 · La CSP bloquea las fuentes del panel · Menor · Cerrado

- **Cómo se encontró:** Lighthouse, auditoría "errores en la consola" (buenas prácticas 92 en las 15 pantallas).
- **Pasos:** con la app levantada con `docker compose`, abrir cualquier pantalla y mirar la consola del navegador.
- **Esperado:** sin errores en la consola; el panel con Manrope y JetBrains Mono, como dice su manual de diseño.
- **Obtenido:** "Loading the stylesheet 'https://fonts.googleapis.com/…' violates the following Content Security Policy directive: style-src 'self' 'unsafe-inline'" en todas las pantallas. El panel se veía con la fuente del sistema.
- **Causa raíz:** `admin-tema.css` (15/11) traía las dos fuentes de Google Fonts con un `@import`. La CSP del nginx (D-05, 04/12) solo permite hojas y fuentes propias, y la bloquea. El arreglo de D-15 pasó Righteous a `@fontsource` porque estaba en el `index.html`, que es lo que miró ZAP; este `@import` está dentro de una hoja de estilos.
- **Por qué no lo vieron los tests:** los E2E no miran la consola, y con `npm run dev` no hay CSP: las fuentes cargan. Solo falla detrás del nginx.
- **Arreglo (14eeca9 y 57488f3):** Manrope y JetBrains Mono pasan a `@fontsource`, con los pesos que usa el tema. Con eso el test seguía en rojo: Vite metía en línea, como `data:`, los subconjuntos de menos de 4 KB, y la CSP también los bloqueaba (21 violaciones por pantalla). `vite.config.ts` deja las fuentes siempre como archivo.
- **Test:** `e2e/lighthouse/auditoria.spec.ts` pide que ninguna pantalla tenga violaciones de la CSP en la consola. Antes del arreglo fallaba en todas (`docs/testing/evidencias/lighthouse/test-antes-de-los-arreglos.txt`).

### D-32 · Leyenda de los gráficos del panel con poco contraste · Menor · Cerrado

- **Cómo se encontró:** Lighthouse, auditoría de contraste en `/admin/reportes/operacion` (accesibilidad 97).
- **Pasos:** con el sistema operativo en modo claro, abrir `/admin/reportes/operacion`.
- **Esperado:** texto con contraste de 4,5 o más (WCAG 1.4.3).
- **Obtenido:** la leyenda de los gráficos, en los colores de cada serie, con contraste de 2,72 a 3,34 sobre el fondo del panel (`#1a1f2b`).
- **Causa raíz:** los colores de las series (`reportes-areas.css`) tienen una versión para fondo claro y otra para fondo oscuro, y cambian con `prefers-color-scheme`. El panel es siempre oscuro, aunque el sistema esté en claro: quedaban los tonos pensados para fondo claro.
- **Arreglo (4e7c336):** dentro del panel (`:root[data-panel='admin']`) se usan siempre los tonos para fondo oscuro.
- **Test:** `e2e/lighthouse/auditoria.spec.ts` pide que no falle ninguna auditoría de accesibilidad; antes del arreglo fallaba el contraste en esa pantalla.

### D-33 · El webhook de Mercado Pago deja inventar líneas del log · Menor · Cerrado

- **Cómo se encontró:** SonarCloud, en el CI, regla `javasecurity:S5145` (log injection). Es *taint analysis*: sigue el dato desde el pedido hasta el log, y SonarQube Community no lo tiene, por eso no salió en el análisis local.
- **Pasos:** con Mercado Pago configurado (`MP_ACCESS_TOKEN` y `MP_WEBHOOK_SECRET`), `POST /api/pagos/webhook/mercadopago?type=payment&data.id=123%0d%0aINFO%20pago%20123%20confirmado` con una `x-signature` cualquiera. No hace falta sesión: el webhook es público. Se reprodujo con los dos tests de abajo, que llaman al controller y al service con ese id; no por HTTP, porque en local y en el servidor Mercado Pago está sin configurar (pasarela simulada) y el webhook responde 200 antes de llegar a esos logs.
- **Esperado:** el aviso de firma inválida queda en una sola línea del log.
- **Obtenido:** el log queda partido y la segunda línea, `INFO pago 123 confirmado: se rechaza`, parece una entrada propia. Lo mismo en `MercadoPagoService` cuando la API de Mercado Pago no reconoce el id. Salida en `docs/testing/evidencias/defectos/D-33-test-antes-del-arreglo.txt`.
- **Causa raíz:** los dos `log.warn` escribían `paymentId` tal cual, y llega de la query o del cuerpo de un pedido que manda cualquiera.
- **Impacto:** no da acceso a nada, pero con Mercado Pago configurado ensucia la bitácora con la que se investiga un problema de pagos: cualquiera puede escribir líneas falsas que parezcan del sistema. En el deploy actual, sin Mercado Pago, no se llega a esos logs.
- **Arreglo (bc02388, Parte A):** el id se escribe sin `\r`, `\n` ni `\t`.
- **Test:** `MercadoPagoControllerTest#conFirmaInvalidaSeRechaza_yElIdNoParteLaLineaDelLog` y `MercadoPagoServiceTest#unPagoQueMpNoReconoceSeIgnora_ySuIdNoParteLaLineaDelLog` mandan un id con `\r\n` y miran el log. Antes del arreglo fallaban los dos; después pasan.

## Descartados (no son defectos)

| Hallazgo | Fuente | Por qué se descarta | Evidencia |
|---|---|---|---|
| SQL Injection (alerta 40018, High) en `/api/auth/register` y `/api/usuarios` | ZAP, escaneo activo | La condición verdadera y la falsa devuelven exactamente la misma respuesta (400 por validación); no quedó ningún usuario con esos valores; las consultas son de Spring Data con parámetros | `seguridad/evidencias/zap/falso-positivo-sqli.txt` |
| 503 en `POST /api/pagos/{id}/checkout` | ZAP, escaneo activo | En local Mercado Pago está en modo simulado y sin `MP_ACCESS_TOKEN`: el 503 "no está configurado" es la respuesta prevista | Respuesta del endpoint |

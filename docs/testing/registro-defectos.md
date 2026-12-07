# Registro de defectos

PeopleBikes · Grupo 3 · Entrega final 07/12/2026

Todo defecto encontrado durante las pruebas, con su severidad, cómo se encontró y qué lo cerró.
La severidad sigue la tabla del [plan de pruebas](plan-de-pruebas.md#9-severidad-de-los-defectos).
Cada defecto cerrado tiene un test que falla sin el arreglo y pasa con él; ese test es la
evidencia. Los ids de Jira se completan al cargar cada defecto en el tablero del equipo.

## Resumen

| | Bloqueante | Crítica | Mayor | Menor | Total |
|---|---|---|---|---|---|
| Encontrados | 1 | 3 | 11 | 10 | 25 |
| Cerrados | 1 | 3 | 11 | 9 | 24 |
| **Abiertos** | **0** | **0** | **0** | **1** | **1** |

**Criterio de salida** (0 Bloqueantes, 0 Críticos, 3 Mayores o menos con workaround): **se cumple**.
El único abierto es D-20, Menor, con workaround y aceptado (ver abajo).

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

(A) y (B): parte del trabajo a la que pertenece el código. Los de la Parte A que se arreglaron en
la Parte B (D-18, D-25 en `GlobalExceptionHandler`, D-11 en el `Dockerfile`, D-12 en el `pom.xml`)
se avisaron al responsable de la Parte A.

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
- **Arreglo:** el alta y el traslado controlan el lugar antes de mover la primera bici. Las bicis que llegan rotas de un viaje o van al taller no se rechazan: un taller no deja una bici averiada en la calle. Tests: `MovimientoBicisServiceTest.unLoteQueNoEntraEnElAlmacenDestinoNoMueveNinguna`, `BicicletaServiceTest.enUnAlmacenLlenoNoEntraUnaBiciNueva` y sus casos de borde.

### D-25 · Pedido mal armado da 500 · Mayor

- **Pasos:** `GET /api/tickets?=` con un token válido, o `POST /api/migraciones` con un multipart roto.
- **Esperado:** 400 en Problem Details.
- **Obtenido:** 500 "error interno" y un stack trace en el log por cada pedido (164 en un escaneo).
- **Causa raíz:** `MultipartException` (Spring) e `InvalidParameterException` (Tomcat) no tenían manejador y caían en el genérico de 500.
- **Arreglo:** manejador para las dos que responde 400; el archivo demasiado grande sigue en 413. Test: `PedidoMalArmadoTest`.
- **Por qué Mayor:** un cliente puede llenar el log de errores a voluntad y disparar alertas falsas de "error interno".

## Descartados (no son defectos)

| Hallazgo | Fuente | Por qué se descarta | Evidencia |
|---|---|---|---|
| SQL Injection (alerta 40018, High) en `/api/auth/register` y `/api/usuarios` | ZAP, escaneo activo | La condición verdadera y la falsa devuelven exactamente la misma respuesta (400 por validación); no quedó ningún usuario con esos valores; las consultas son de Spring Data con parámetros | `seguridad/evidencias/zap/falso-positivo-sqli.txt` |
| 503 en `POST /api/pagos/{id}/checkout` | ZAP, escaneo activo | En local Mercado Pago está en modo simulado y sin `MP_ACCESS_TOKEN`: el 503 "no está configurado" es la respuesta prevista | Respuesta del endpoint |

# Informe de ejecución de pruebas (punto 44)

PeopleBikes · Grupo 3 · Entrega final 07/12/2026 · Rama `julian-final`

Resultados de todas las pruebas del [plan](plan-de-pruebas.md), corridas el 06 y el 07/12/2026 (hora de
Argentina). El §2 dice sobre qué build corrió cada una. Cada número sale de una corrida con su salida guardada en el repo;
la columna **Evidencia** dice dónde.

## 1. Resumen y criterios de salida

| Criterio de salida (plan §6) | Umbral | Resultado | ¿Cumple? |
|---|---|---|---|
| Defectos abiertos | 0 Bloqueantes, 0 Críticos, 3 Mayores o menos con workaround | 0 Bloqueantes, 0 Críticos, 0 Mayores, 2 Menores (D-20 aceptado, D-26) | **Sí** |
| Historias | 100 % ejecutadas; 95 % o más de los criterios pasados; ningún Must fallado | 72 de 72 ejecutados y pasan (100 %). HU-05.3 y HU-13.6 fallaban por D-28 y D-27 (Parte A); se arreglaron | **Sí** |
| Tests automatizados | 100 % en verde, sin inestables (3 corridas iguales) | Backend 852 de 852, 3 corridas iguales; E2E 5 de 5, 3 corridas iguales; los dos pasan también en el CI de GitHub | **Sí** |
| Cobertura de la capa de negocio | 80 % de líneas y 70 % de ramas | 96,3 % y 90,5 % | **Sí** |
| Mutation score | 60 % o más | 87,7 % | **Sí** |
| Carga | p95 < 500 ms y < 1 % de errores, 50 usuarios, 5 min | p95 149,7 ms, 0,00 % de errores | **Sí** |
| ZAP | 0 High; cada Medium justificada | 0 High reales (1 falso positivo reproducido); 1 Medium justificada | **Sí** |
| Dependencias | 0 CVE críticas o altas sin mitigar | 0 | **Sí** |
| Secretos | 0 hallazgos de gitleaks sin justificar | 0 (5 falsos positivos revisados y exceptuados) | **Sí** |
| Sonar | Quality Gate aprobado, 0 bugs Blocker/Critical, 0 vulnerabilidades, duplicación de 3 % o menos | SonarCloud en el CI: Quality Gate aprobado, 0 bugs, 0 vulnerabilidades, 0 code smells, 0 hotspots, duplicación 0,2 %. Antes, SonarQube local con la misma configuración: lo mismo | **Sí** |
| Accesibilidad | Lighthouse 90 o más en accesibilidad en todas las pantallas auditadas | 100 en las 30 auditorías (15 pantallas, celular y escritorio) | **Sí** |

**Veredicto:** la versión cumple todos los criterios de salida. El CI corre en GitHub en cada push: la
última corrida (commit `e0ff87c`) pasó los cinco jobs (backend con SonarCloud y su Quality Gate, front,
E2E, Trivy y gitleaks). Esa misma versión está desplegada en https://peoplebikes.autoplants.com.ar y
pasó los 20 chequeos de la verificación desde afuera (§11).

Dos criterios Must fallaban por defectos de la Parte A (D-27 y D-28). Primero se registraron sin tocar
ese código; después el grupo decidió arreglarlos, cada uno en su commit y con un test que falla sin el
arreglo (`TomarTicketConcurrenteTest` y `PagoServiceTest`). Hay que avisarle al responsable de la Parte A.

## 2. Entorno

| | |
|---|---|
| Máquina | Mac con Apple Silicon (arm64), macOS 26.5 |
| Docker | 29.4.0, Compose v2 |
| Backend | Spring Boot 4.1.3, compilado para Java 17 (JDK local 22); tests con H2 en memoria y ActiveMQ embebido |
| Front | React 19 + Vite 8, Node 26 local (el CI usa Node 22) |
| App bajo prueba | `docker compose up --build` desde un **clon limpio** de `julian-final`, sin `.env` y sin caché de build (`evidencias/ejecucion/clon-limpio.txt`). Después se reconstruyeron las imágenes con cada tanda de cambios (D-29; D-27 y D-28; los arreglos de SonarQube y Lighthouse; sin la funcionalidad de IA; los arreglos de SonarCloud). El **build final** es el backend y el front construidos el 07/12 a la 01:38, sin cambios en el código después salvo comentarios (`e0ff87c`); sobre él corrieron todas las pruebas de este informe salvo los scripts de D-27 y D-28, que corrieron sobre un build anterior con esos arreglos (`evidencias/defectos/`) |
| CI | GitHub Actions (`.github/workflows/ci.yml`) en cada push a `julian-final`: backend (`mvnw verify` + SonarCloud con su Quality Gate), front (lint y build), E2E contra el compose, Trivy y gitleaks. Última corrida: https://github.com/JulianMauro/PeopleBikes/actions/runs/47751280751, los cinco jobs en verde |
| Producción | VPS con Ubuntu 26.04 y `docker-compose.prod.yml` (Caddy con HTTPS de Let's Encrypt), en https://peoplebikes.autoplants.com.ar, con el commit `e0ff87c` (§11) |

## 3. Tests del backend

`bash ./mvnw -B verify`, tres veces seguidas, sobre el código final (arreglos de D-27, D-28, D-30 y D-33, los de SonarQube y SonarCloud, y sin la funcionalidad de IA):

| Corrida | Tests | Fallas | Errores | Salteados | Duración | Evidencia |
|---|---|---|---|---|---|---|
| 1 | 852 | 0 | 0 | 0 | 1:15 min | `evidencias/ejecucion/backend-corrida-1.txt` |
| 2 | 852 | 0 | 0 | 0 | 1:07 min | `evidencias/ejecucion/backend-corrida-2.txt` |
| 3 | 852 | 0 | 0 | 0 | 1:08 min | `evidencias/ejecucion/backend-corrida-3.txt` |

No hay tests salteados: el único que había, `SugerenciaEnVivoTest`, probaba la IA real y se fue con esa funcionalidad.
Tres corridas iguales: **sin tests inestables**, tampoco el de concurrencia de D-27
(`TomarTicketConcurrenteTest`). Antes de los arreglos de D-27 y D-28 eran 865 tests y después 869, las dos veces con 3 corridas iguales; después se sumaron 5, de D-30 (`VencimientoProgramadoTest`, 2) y de los arreglos de SonarQube (`OperacionResponseTest`, 2, y uno en `GatewayIATest`), y al quitar la funcionalidad de IA se fueron sus 25 tests (gateway, proveedor y sugerencias): quedaron 849, también con 3 corridas iguales. Los arreglos de SonarCloud sumaron 3 (`MercadoPagoControllerTest`, uno en `MercadoPagoServiceTest` y uno en `ReporteControllerTest`): 852. El defecto D-10 (un test que dependía del orden de
ejecución) se encontró y cerró antes de estas corridas.

### Cobertura (JaCoCo)

| Alcance | Líneas | Ramas | Al empezar |
|---|---|---|---|
| Capa de negocio (`modulos/*/service`) | **96,3 %** | **90,5 %** | 67,0 % y 55,4 % |
| Todo el backend | 90,5 % | 79,8 % | 70,4 % y 54,7 % |

Datos: `evidencias/ejecucion/jacoco.csv`, de la corrida 3 (el reporte HTML se genera en `target/site/jacoco/`). El piso
que corta el build está en el `pom.xml` (67 % y 55 %, el valor de partida). Subirlo a la meta de 80 % y
70 % queda propuesto para la Parte A, dueña del `pom.xml`.

### Mutation testing (PIT 1.30.2)

Sobre todas las clases `modulos/*/service`:

| | Mutantes | Detectados | Sobrevivieron | Sin cobertura | Mutation score | Test strength |
|---|---|---|---|---|---|---|
| **Total** | 1.497 | 1.313 | 106 | 78 | **87,7 %** | 92,5 % |
| Módulos de la Parte B | 1.168 | 1.054 | 84 | 30 | 90,2 % | 92,6 % |
| Módulos de la Parte A | 329 | 259 | 22 | 48 | 78,7 % | 92,2 % |

Todos los módulos de la Parte B superan el 60 %: 100 % en almacén, auditoría, auth, cupón, flota,
mantenimiento, membresía, monitoreo, soporte y usuario; admin 97,7 %, logística 97,6 %, operación 95,7 %,
migración 86,9 % y reportes 77,5 %. El único por debajo es `saludo` (Parte A), con un solo mutante.
Por módulo: `evidencias/ejecucion/pit-por-modulo.csv`; resumen: `pit-resumen.txt`. La corrida tarda
6 min 6 s. Con los arreglos de D-27 y D-28 aparecieron 3 mutantes nuevos en `pago` y `tickets`, y los
3 se detectan. Repetida sobre el código final (D-30, los arreglos de SonarQube y sin la funcionalidad
de IA, que no estaba en la capa de servicios) dio exactamente lo mismo, módulo por módulo. Los
arreglos de SonarCloud no cambian código de la capa de servicios (en `UsuarioService` y
`MigracionService` solo agregan un comentario; `MercadoPagoService` está en `pago/mercadopago`), así
que no se volvió a correr.

`auth` no tenía tests propios y daba 2 de 8; se agregó `AuthServiceTest` y quedó en 8 de 8 (ahora
también en la corrida completa). Entre dos corridas el total puede variar en 1 o 2 mutantes, los que
terminan por *timeout*.

## 4. E2E (Playwright)

5 escenarios contra el build final (`cd e2e && npx playwright test`), tres veces seguidas:

| Corrida | Resultado | Duración | Evidencia |
|---|---|---|---|
| 1 | 5 de 5 | 12,2 s | `evidencias/ejecucion/e2e-corrida-1.txt` |
| 2 | 5 de 5 | 10,8 s | `evidencias/ejecucion/e2e-corrida-2.txt` |
| 3 | 5 de 5 | 10,7 s | `evidencias/ejecucion/e2e-corrida-3.txt` |

Sobre cada build anterior también se corrieron 3 veces, con el mismo resultado: antes del arreglo de
D-29 (11,7, 11,0 y 10,9 s), después (11,2, 11,1 y 11,2 s), con los arreglos de D-27 y D-28 (11,2, 11,1
y 11,2 s), con los de SonarQube y Lighthouse (11,6, 10,5 y 10,4 s) y sin la funcionalidad de IA, antes de
los arreglos de SonarCloud (11,7, 10,8 y 10,6 s). El CI los corre en cada push.

Escenarios: registro e ingreso; contratar y pagar un plan; sacar y devolver una bici; ticket que toma un
admin; un admin crea una estación. Cada corrida crea sus propios datos por la API.

## 5. API y contrato (Postman + Newman)

`bash postman/correr.sh` contra el nginx del compose, sobre el build final: **38 pedidos, 135
verificaciones, 0 fallas** (`postman/resultados/salida.txt` y `junit.xml`). Sobre los builds anteriores
había dado lo mismo.

Cada respuesta exitosa se valida contra el esquema de `/api/docs` y cada error contra Problem Details.
Desvíos del contrato que quedan en el log (D-26, Menor, Parte A):

- 11 respuestas 201 de altas que el contrato documenta como 200.
- 16 respuestas con campos en `null` que el esquema no marca como opcionales.

## 6. Carga (k6)

`bash carga/correr.sh`: 50 usuarios virtuales durante 5 minutos sobre login, estaciones, sacar y
devolver la bici (`carga/resultados/resumen.txt`).

| Pedido | p95 | Mediana | Máximo | Meta p95 < 500 ms |
|---|---|---|---|---|
| todos (carga) | 149,7 ms | 6,1 ms | 712,5 ms | Cumple |
| login | 200,6 ms | 119,1 ms | 712,5 ms | Cumple |
| estaciones | 5,0 ms | 2,2 ms | 60,8 ms | Cumple |
| iniciar viaje | 10,3 ms | 6,7 ms | 73,8 ms | Cumple |
| finalizar viaje | 11,8 ms | 5,0 ms | 96,1 ms | Cumple |

Errores HTTP: **0,00 %** (0 de 19.623 pedidos; meta < 1 %). 19.623 pedidos en total (62,1 por segundo) y
4.800 sesiones completas. Terminó el 07/12 a la 01:49 (hora de Argentina) sobre el build final. Las
corridas anteriores también cumplieron, todas sin errores: p95 149,8 ms (clon limpio), 149,1 ms (un build
previo) y 130,1 ms (con los arreglos de SonarQube y Lighthouse). Una corrida sobre el build sin IA,
anterior a los arreglos de SonarCloud, no se tomó como evidencia: coincidió con una compilación de Maven
en la misma máquina (p95 168,3 ms, igual sin errores y por debajo de la meta).

En una corrida anterior, un primer intento se cortó al empezar: el login del admin dio 429 "demasiados
intentos fallidos". Corrió justo después de ZAP, que manda logins rotos, y el limitador cuenta por IP;
lo más probable es que el contenedor de k6 haya recibido la misma IP interna de Docker que el de ZAP.
Es el limitador de SEC-02 funcionando. Se esperó a que venciera el bloqueo (7 minutos) y se repitió.

El login es el más lento a propósito: BCrypt cuesta lo mismo para un atacante que prueba claves.

## 7. Seguridad

Detalle en el [informe de seguridad](informe-seguridad.md).

| Prueba | Resultado | Evidencia |
|---|---|---|
| SEC-01 a SEC-12 (script propio, contra el build final; las corridas anteriores habían dado lo mismo) | 11 CUMPLEN y 1 CUMPLE PARCIAL (SEC-08, por D-20) · 83 de 84 checks | `seguridad/evidencias/final/` |
| ZAP baseline (front) | 0 High · 1 Medium · 1 Low, justificadas | `seguridad/evidencias/zap/baseline.*` |
| ZAP API scan (activo, como cliente) | 0 vulnerabilidades reales; 1 High falso positivo, reproducido | `seguridad/evidencias/zap/api.*` |
| Trivy (imágenes y npm) | 0 CVE críticas o altas (antes: 104) | `seguridad/evidencias/trivy/` |
| gitleaks (todo el historial) | 0 hallazgos (5 falsos positivos exceptuados) | `docs/testing/evidencias/gitleaks/` |
| SonarCloud (*taint analysis*, en el CI) | 0 vulnerabilidades (la primera corrida: 7 Menores; 4 arregladas, entre ellas D-33, y 3 falsos positivos) | `docs/testing/evidencias/sonar/sonarcloud.txt` |
| Deploy de producción, desde afuera | 20 de 20 (HTTPS, TLS 1.3, HSTS, cabeceras, sin actuator ni H2, solo 22, 80 y 443) | `docs/testing/evidencias/deploy/` |

SEC, ZAP y Trivy corrieron sobre el build final (§2), el 07/12 entre la 01:41 y la 01:52. ZAP dio
las mismas alertas que en las corridas anteriores, con 113 endpoints en vez de 114 (se fue el de la
sugerencia con IA). El High de SQL Injection cambia de variante en cada corrida (comillas simples,
dobles, `OR 1=1` sin comillas); el script que lo reproduce manda todas y da lo mismo: la condición verdadera y la falsa responden igual y no queda ninguna fila en la base
(`falso-positivo-sqli.txt`). El baseline ve ahora las fuentes `woff2` que sirve la propia app (D-31). El
primer escaneo activo de ZAP fue el que encontró D-25; en el último, el único 5xx es el 503 esperado de
Mercado Pago en modo simulado.

## 8. Front, accesibilidad y análisis estático

| Prueba | Resultado | Evidencia |
|---|---|---|
| Lint (`npm run lint -- --deny-warnings`) | 0 avisos, 0 errores (al empezar: 15 avisos, D-08) | `evidencias/ejecucion/lint-front.txt` |
| Build (`tsc -b && vite build`, dentro de la imagen) | OK | `evidencias/ejecucion/clon-limpio.txt` |
| Responsive (`npx playwright test -c responsive.config.ts`): 15 pantallas a 360, 768 y 1280 px, ninguna se desplaza a lo ancho | 9 de 9 sobre el build final; antes del arreglo de D-29, 2 de 9 fallaban | `evidencias/ejecucion/responsive.txt` y `responsive-antes-de-D-29.txt` |
| Lighthouse (`npx playwright test -c lighthouse.config.ts`): las mismas 15 pantallas, en celular y en escritorio, con la sesión iniciada | Accesibilidad **100** en las 30 auditorías (antes de los arreglos, mínimo 97). Mínimos de la corrida final: rendimiento 97, buenas prácticas 96, SEO 100 | `evidencias/lighthouse/` |
| SonarQube local (mismo `sonar-project.properties` que SonarCloud) | 0 bugs, 0 vulnerabilidades, 0 code smells, 0 hotspots, calificaciones A, duplicación 0,2 %, Quality Gate aprobado (primera pasada: 45 bugs, 6 vulnerabilidades, 62 code smells) | `evidencias/sonar/resultado.txt` |
| SonarCloud (en el CI, en cada push) | 0 bugs, 0 vulnerabilidades, 0 code smells, 0 hotspots, calificaciones A, cobertura 87,8 %, duplicación 0,2 %, Quality Gate aprobado (primera corrida: 7 vulnerabilidades Menores) | `evidencias/sonar/sonarcloud.txt` |

**Lighthouse.** La primera corrida ya daba 97 o más de accesibilidad en todas las pantallas (el mínimo
del punto 38 es 90), pero encontró dos defectos: D-31 (la CSP bloqueaba las fuentes del panel, con un
error en la consola de cada pantalla) y D-32 (contraste de la leyenda de los gráficos del panel). Además
se arreglaron la meta description y el `robots.txt` (SEO 82 → 100), el orden de los títulos de
`/planes` y los saltos de diseño al cargar `/planes` y `/cuenta` (rendimiento 82 → 100 en el celular).
El test pide 90 o más de accesibilidad, ninguna auditoría de accesibilidad fallada y ninguna violación
de la CSP; contra el build anterior a los arreglos falla en los tres grupos
(`evidencias/lighthouse/test-antes-de-los-arreglos.txt`). El rendimiento se registra pero no es
criterio: depende de la máquina y varía entre corridas. En tres corridas intermedias `/admin/pagos` en
escritorio dio 78, 81 y 79 (la última mientras Maven compilaba en la misma máquina) por un salto de
diseño en los primeros 375 ms que no se reprodujo midiendo en un navegador común (0,11); en la final dio
100. Las buenas prácticas de `/` quedan en 96 por el 404 de
`/api/viajes/actual` cuando no hay viaje en curso, que es la respuesta prevista de la API (Parte A).

**SonarQube.** Antes de SonarCloud se corrió SonarQube Community 26.12 en Docker con la misma
configuración. De los 113 hallazgos de la primera pasada, uno era un defecto real que ningún test había
visto: D-30 (`java:S2229`, el proceso de vencimientos no guardaba nada y repetía los avisos cada hora).
El resto se arregló, salvo tres falsos positivos justificados: el CSRF apagado y el DDL de
`SincronizadorChecksDeEnums` (`NOSONAR` con la razón en el código) y los `role="cell"` de las tablas
apiladas (excluidos en `sonar-project.properties`, con la razón). Detalle por regla en
`evidencias/sonar/resultado.txt`.

**SonarCloud.** Con la rama subida, el CI analiza cada push con SonarCloud y falla si no pasa el
Quality Gate. SonarCloud hace *taint analysis* (sigue los datos desde el pedido hasta donde se usan),
que SonarQube Community no tiene, y la primera corrida encontró 7 vulnerabilidades Menores que el
análisis local no podía ver. Una era un defecto real de la Parte A: D-33, el webhook de Mercado Pago
escribía en el log el id del pago tal como llega, y con un salto de línea se podían inventar líneas
del log. Las otras: dos `localStorage.setItem` del token en `client.ts` (Parte A; ahora solo se guarda
algo con forma de JWT), el log de la exportación CSV (área y tabla ya validadas; igual se escriben sin
saltos de línea) y tres falsos positivos por el id del usuario autenticado, que SonarCloud toma como
entrada del usuario (`NOSONAR` con la razón). La última corrida da 0 vulnerabilidades y 0 hotspots,
con cobertura de 87,8 % (`evidencias/sonar/sonarcloud.txt`).

## 9. Lo que no se pudo ejecutar

El CI y SonarCloud, que faltaban en la versión anterior de este informe, ya corren en GitHub (§2 y §8).

| Qué | Por qué | Qué falta |
|---|---|---|
| ZAP, Lighthouse y las suites con sesión contra producción | En producción no se crean usuarios de prueba ni se usa la cuenta del admin: el servidor se verificó desde afuera y sin sesión (§11). Las suites corrieron contra la misma versión en local | Si se quiere, correrlas contra el dominio con una cuenta de prueba creada para eso |
| Mercado Pago real | No hay credenciales de Mercado Pago: en local y en el servidor la pasarela está en modo simulado | Con `MP_ACCESS_TOKEN` y `MP_WEBHOOK_SECRET` en el `.env`, probar un pago y el webhook en el sandbox de Mercado Pago |

## 10. Defectos

33 encontrados, 31 cerrados, 2 abiertos. Detalle en el [registro de defectos](registro-defectos.md).

| | Bloqueante | Crítica | Mayor | Menor | Total |
|---|---|---|---|---|---|
| Encontrados | 1 | 3 | 13 | 16 | 33 |
| Cerrados | 1 | 3 | 13 | 14 | 31 |
| Abiertos | 0 | 0 | 0 | 2 | 2 |

Abiertos: D-20 (Menor, aceptado: consola de ActiveMQ de desarrollo con `admin`/`admin`) y D-26 (Menor,
contrato OpenAPI, Parte A: se registró sin tocar su código y hay que avisarle a su responsable).
D-27 y D-28, también de la Parte A, se cerraron en esta entrega: `TicketService.tomar` bloquea la fila
del ticket, y a un cliente un pago inexistente le responde el mismo 403 que uno ajeno. Los scripts HTTP
que los reproducían dan ahora 0 de 25 con los dos admins en 200 y 403 en los cuatro pedidos de D-28
(`docs/testing/evidencias/defectos/*-despues-del-arreglo.txt`).

En la última vuelta aparecieron tres más, los tres en la Parte B y ya cerrados: D-30 (Mayor) lo encontró
SonarQube y D-31 y D-32 (Menores) los encontró Lighthouse. Cada uno tiene un test que falla sin el
arreglo: `VencimientoProgramadoTest` y `e2e/lighthouse/auditoria.spec.ts`. Después, D-33 (Menor, Parte A)
lo encontró SonarCloud en el CI: el webhook de Mercado Pago dejaba inventar líneas del log. Se arregló
en un commit aparte, con dos tests que fallan sin el arreglo (`MercadoPagoControllerTest` y
`MercadoPagoServiceTest`); hay que avisarle al responsable de la Parte A.

## 11. Deploy de producción

La versión final está en **https://peoplebikes.autoplants.com.ar**: un VPS con Ubuntu 26.04, Docker y
`docker-compose.prod.yml` (Caddy con certificado de Let's Encrypt delante del nginx del front; solo
Caddy publica puertos; firewall con 22, 80 y 443). El último deploy fue el 07/12 a la 01:48, con el
commit `e0ff87c`, el mismo que pasó el CI (`evidencias/deploy/despliegue.txt`).

`bash seguridad/verificar-deploy.sh peoplebikes.autoplants.com.ar 216.151.165.223` lo revisa desde
afuera, sin iniciar sesión ni crear datos: **20 de 20** (`evidencias/deploy/verificacion.txt`). Cubre
DNS, redirección a HTTPS, certificado y TLS 1.3, HSTS y el resto de las cabeceras, que la API pida token
y no muestre stack traces, que `/actuator` y `/h2-console` no lleguen a nada, y que de 23 puertos solo
respondan 22, 80 y 443. Es lo que SEC-05 no podía probar en local, sin TLS. El primer deploy (07/12 a
la 01:12, todavía con la funcionalidad de IA) también había dado 20 de 20.

En el servidor desplegado se comprobó además que no queda nada de la IA: el `app.jar` no tiene la
biblioteca de Anthropic ni los paquetes de la sugerencia, y el front no tiene el botón.

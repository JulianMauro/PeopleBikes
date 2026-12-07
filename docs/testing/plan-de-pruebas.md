# Plan y estrategia de pruebas (punto 41)

PeopleBikes · Grupo 3 · Entrega final 07/12/2026 · Responsable del QA: Julián Mauro

## 1. Objetivo

Demostrar con evidencia ejecutada que PeopleBikes cumple sus historias de usuario
([historias-de-usuario.md](historias-de-usuario.md)) y los umbrales de la cátedra: funcional, integración,
resiliencia, seguridad y rendimiento. Todo número de los informes sale de una corrida guardada en el repo
o en el CI.

## 2. Alcance

**Dentro:**

| Área | Qué se prueba |
|---|---|
| API REST (backend Spring Boot) | Las 18 historias: cuentas, roles, planes, pagos, viajes, penalizaciones, estaciones, flota, logística, tickets, IA, notificaciones, reportes, cupones y operación de flota |
| Front (React) | Los 5 flujos críticos de punta a punta (E2E), lint y build |
| Integraciones | Mercado Pago (modo simulado y cliente con timeout), Geocoding, ActiveMQ (cola, tópico, DLQ, outbox), SOAP municipal (mock con WSDL), IA (gateway) |
| No funcional | Carga (50 usuarios, 5 min), seguridad (OWASP API Top 10, ZAP, dependencias, secretos), análisis estático |

**Fuera** (y por qué):

- Mercado Pago real: se usa el modo simulado y un cliente probado con respuestas simuladas; el checkout real necesita cuentas de prueba de MP y una URL pública.
- La IA real: los tests usan un servidor que imita a la API de Claude. Hay un test en vivo (`SugerenciaEnVivoTest`) que solo corre con clave (queda salteado en el CI).
- Navegadores distintos de Chromium y dispositivos físicos: los E2E corren en Chromium.
- El Migration Manager (SUPERADMIN): ya tenía su propia suite y no cambió en esta entrega.

## 3. Niveles y herramientas

| Nivel | Herramienta | Qué cubre | Dónde | Corre en CI |
|---|---|---|---|---|
| Unitario | JUnit 5, Mockito, AssertJ | Reglas de negocio de cada service, entidades y máquina de estados | `src/test/java/.../modulos/*/service`, `entity` | Sí |
| Integración | Spring Boot Test, MockMvc, H2, ActiveMQ embebido | Controllers + seguridad + JPA + mensajería real; Problem Details; Idempotency-Key; ETag | `web/`, `seguridad/`, `mensajeria/`, `*ControllerTest` | Sí |
| Contrato | OpenAPI publicada en `/api/docs`; validación contra el WSDL | Que las respuestas cumplan el contrato publicado; mensajes SOAP contra el WSDL | `RegistroMunicipalClienteTest`, `postman/` | Sí |
| Resiliencia | ActiveMQ embebido que se apaga y prende; servidores HTTP falsos lentos | Broker caído, duplicados, DLQ, timeouts de 5 s, circuit breaker | `ResilienciaMensajeriaTest`, `MercadoPagoServiceTest`, `RegistroMunicipalClienteTest`, `GatewayIATest` | Sí |
| Mutation | PIT | Que los tests fallen si se rompe la lógica | `mvnw ... pitest:mutationCoverage` | No (tarda); se corre por módulo |
| E2E | Playwright (Chromium) | 5 flujos de usuario por la UI, contra la app levantada con Docker | `e2e/` | Sí |
| Carga | k6 | 50 usuarios, 5 min: login, estaciones, sacar y devolver bici | `carga/` | No (dura 5 min); se corre local |
| Seguridad dinámica | Script propio (SEC-01 a SEC-12), OWASP ZAP | Autenticación, BOLA, BFLA por rol, mass assignment, headers, errores, logs | `seguridad/` | No; se corre local contra Docker |
| Dependencias | Trivy | CVE críticas y altas en el jar, las imágenes y npm | `seguridad/dependencias.sh` | Sí |
| Secretos | gitleaks | Todo el historial de git | `.gitleaks.toml` | Sí |
| Estático | SonarCloud (en el CI) y SonarQube local antes de subir, oxlint | Bugs, vulnerabilidades, duplicación, code smells | `sonar-project.properties` | Sí (con el token cargado) |
| Accesibilidad y front | Lighthouse sobre Playwright, chequeo responsive | Accesibilidad, buenas prácticas y SEO de 15 pantallas en celular y escritorio, con la sesión iniciada; que ninguna se desplace a lo ancho a 360, 768 y 1280 px | `e2e/lighthouse/`, `e2e/responsive/` | No; se corre local contra Docker |

## 4. Entornos

| Entorno | Para qué | Cómo |
|---|---|---|
| Tests del backend | Unitarios e integración | Java 17, perfil `h2` (base en memoria) y ActiveMQ embebido. Sin Docker. |
| Local con Docker | E2E, carga, seguridad, demo | `docker compose up --build`: PostgreSQL 17, ActiveMQ 6.1, mock SOAP, backend, nginx, pgAdmin. Valores por defecto, sin `.env`. |
| CI | Todo lo automatizable | GitHub Actions, `ubuntu-latest`, en cada push, PR y tag. |
| Servidor (VPS) | Demo pública | `docker-compose.prod.yml` con Caddy y HTTPS ([DEPLOY.md](../../DEPLOY.md)). Ahí se verifican TLS, HSTS y la redirección a https. |

## 5. Datos de prueba

- **Unitarios:** se arman en cada test con `testutil/Datos.java` y builders propios. No dependen de una base.
- **Integración:** cada `@SpringBootTest` que necesita la base vacía usa su propia base H2 (ver defecto D-10).
- **E2E y carga:** cada corrida crea por la API lo que necesita (usuarios con email único, estaciones,
  anclajes, bicis, un plan a $0) con nombres que incluyen la hora. Se pueden repetir sobre una base con datos.
- **Seguridad:** usuarios `sec-*@grupo3.test`, que se dan de baja con `node seguridad/tests-seguridad.mjs --limpiar`.
- **Demo:** `node docker/datos-clase.mjs` (4 estaciones, 20 bicis, plan sin espera).
- No se usan datos personales reales.

## 6. Criterios de entrada y de salida

**Entrada** (para empezar a ejecutar):
1. El código compila desde un clon limpio y `docker compose up --build` deja todo *healthy*.
2. Las historias tienen criterios medibles y prioridad.
3. El CI existe y corre en cada push.

**Salida** (para dar la versión por aprobada):

| Criterio | Umbral |
|---|---|
| Defectos abiertos | 0 Bloqueantes, 0 Críticos, 3 Mayores o menos, con workaround documentado |
| Historias | 100 % ejecutadas; 95 % o más de los criterios pasados; ningún criterio Must fallado |
| Tests automatizados | 100 % en verde en el CI, sin tests inestables (3 corridas seguidas iguales) |
| Cobertura de la capa de negocio (`*.service`) | 80 % de líneas y 70 % de ramas |
| Mutation score | 60 % o más |
| Carga | p95 < 500 ms y menos de 1 % de errores, con 50 usuarios durante 5 min |
| ZAP | 0 alertas High; cada Medium justificada |
| Dependencias | 0 CVE críticas o altas sin mitigar |
| Secretos | 0 hallazgos de gitleaks sin justificar |
| Sonar | Quality Gate aprobado, 0 bugs Blocker/Critical, 0 vulnerabilidades, duplicación de 3 % o menos |
| Accesibilidad | Lighthouse 90 o más en accesibilidad en todas las pantallas auditadas |

## 7. Riesgos

Probabilidad e impacto de 1 (bajo) a 3 (alto). Nivel = P × I. Primero se prueba lo de nivel más alto.

| # | Riesgo | P | I | Nivel | Prueba que lo cubre |
|---|---|---|---|---|---|
| R-01 | Se pierden mensajes con el broker caído (tickets que nunca llegan a soporte) | 2 | 3 | **6** | `ResilienciaMensajeriaTest` (apaga y prende ActiveMQ); HU-13.4 |
| R-02 | Un usuario ve u opera datos o pagos de otro (BOLA) | 2 | 3 | **6** | `PagoServiceTest.nadieOperaSobreElPagoDeOtro…`, `TicketServiceTest`, `ChatServiceTest`; SEC-04, SEC-07 |
| R-03 | Un rol entra a funciones de otro rol (BFLA), escalada a ADMIN | 2 | 3 | **6** | `RolSuperadminTest`, `AltaDeAdminsTest`, `ReporteControllerTest`; SEC-03, SEC-11 |
| R-04 | Una bici queda en un estado imposible (dos viajes con la misma bici, bici en viaje y anclada) | 2 | 3 | **6** | Test parametrizado de transiciones (HU-11.4), `ViajeServiceTest` |
| R-05 | Se cobra mal: pago confirmado dos veces, monto manipulado, webhook falso | 2 | 3 | **6** | `PagoServiceTest`, `MercadoPagoServiceTest`, `FirmaWebhookMercadoPagoTest`; SEC-12 |
| R-06 | Mercado Pago, Geocoding, SOAP o la IA no responden y la app se cuelga | 3 | 2 | **6** | Timeouts de 5 s y circuit breaker: `MercadoPagoServiceTest`, `RegistroMunicipalClienteTest`, `GatewayIATest`, `EstacionServiceTest` |
| R-07 | La app no levanta en la PC del docente (G1) | 2 | 3 | **6** | Job E2E del CI con el mismo `docker compose up --build`; prueba desde clon limpio |
| R-08 | Secreto o clave real en el historial (G6) | 1 | 3 | 3 | gitleaks en el CI sobre todo el historial |
| R-09 | Dependencia con CVE crítica explotable | 2 | 2 | 4 | Trivy en el CI (jar y npm) y sobre las imágenes |
| R-10 | Token manipulado, vencido o de otro sistema aceptado | 1 | 3 | 3 | `ProblemDetailsTest`; SEC-01 |
| R-11 | Fuerza bruta sobre el login | 2 | 2 | 4 | `SeguridadEndurecimientoTest`; SEC-02 |
| R-12 | La app no aguanta 50 usuarios a la vez | 2 | 2 | 4 | k6 (`carga/`) |
| R-13 | Inyección de instrucciones en la IA o fuga de datos de otro usuario | 2 | 2 | 4 | `SugerenciaServiceTest`, `ClaudeProveedorTest` |
| R-14 | XXE en la respuesta SOAP | 1 | 3 | 3 | `RegistroMunicipalClienteTest.unaRespuestaConEntidadesExternasSeRechaza` |
| R-15 | Errores que filtran stack traces o datos internos | 2 | 2 | 4 | `ProblemDetailsTest`; SEC-06, SEC-10 |
| R-16 | Tests que pasan aunque se rompa el código | 2 | 2 | 4 | PIT (mutation score), revisión de tests |
| R-17 | Ediciones simultáneas que se pisan | 1 | 2 | 2 | `IdempotenciaYETagTest` (ETag → 412) |
| R-18 | CSV exportado que ejecuta fórmulas en Excel | 1 | 2 | 2 | `EscritorCsvTest.neutralizaLasFormulas…` |

## 8. Ejecución y registro

1. Cada push corre el CI completo. El resultado de cada job queda en GitHub Actions con sus artefactos
   (cobertura, resultados de los tests, reporte de Playwright).
2. Lo que no corre en el CI (carga, ZAP, seguridad dinámica, mutation) se corre local contra la app
   levantada con Docker, y su salida se guarda en el repo (`carga/resultados/`, `seguridad/evidencias/`).
3. Todo defecto encontrado va al [registro de defectos](registro-defectos.md) con su severidad. Si es de un
   módulo de la Parte B se arregla; si es de la Parte A se registra y se avisa. Nunca se cambia un test
   para que pase.
4. El [informe de ejecución](informe-ejecucion.md) se cierra con los números de la corrida final, con todo junto.

## 9. Severidad de los defectos

| Severidad | Criterio |
|---|---|
| Bloqueante | Impide usar el flujo principal o levantar la app |
| Crítica | Pérdida de datos, falla de seguridad explotable o cobro incorrecto |
| Mayor | Una función no anda como dice la historia, pero hay workaround |
| Menor | Detalle sin impacto funcional (lint, mensajes, orden de tests) |

# Informe de seguridad

PeopleBikes · Grupo 3 · Entrega final 07/12/2026 · Corridas del 06 y 07/12/2026 contra la app levantada
con `docker compose up --build` (backend y front construidos desde `julian-final`). La evidencia
guardada es de la versión final (sin la funcionalidad de IA y con los arreglos de SonarCloud), el 07/12
entre las 01:39 y las 01:52, salvo gitleaks, que revisa el historial. El deploy de producción se
verificó aparte desde afuera (§10).

## 1. Resumen

| Prueba | Herramienta | Resultado | Evidencia |
|---|---|---|---|
| Criterios SEC-01 a SEC-12 (OWASP API Top 10) | Script propio con pedidos HTTP reales | 11 CUMPLEN, 1 CUMPLE PARCIAL (SEC-08) · 83 de 84 checks | `seguridad/evidencias/final/` |
| Front: análisis pasivo | OWASP ZAP 2.17.1 baseline | 0 High · 1 Medium · 1 Low (justificadas) | `seguridad/evidencias/zap/baseline.*` |
| API: escaneo activo como cliente | OWASP ZAP 2.17.1 API scan, 113 endpoints | 0 vulnerabilidades reales · 1 High falso positivo (reproducido) | `seguridad/evidencias/zap/api.*`, `falso-positivo-sqli.txt` |
| Dependencias | Trivy 0.77.0 (imágenes y npm) | 0 CVE críticas o altas (antes: 104) | `seguridad/evidencias/trivy/`, `trivy-antes/` |
| Secretos en todo el historial | gitleaks 8.30.1 | 0 hallazgos (5 falsos positivos revisados y exceptuados) | `docs/testing/evidencias/gitleaks/` |
| Análisis estático del código | SonarQube Community 26.12, local | 0 vulnerabilidades y 0 security hotspots (antes: 6 vulnerabilidades, 4 arregladas y 2 falsos positivos justificados) | `docs/testing/evidencias/sonar/` |
| Análisis estático con flujo de datos | SonarCloud, en el CI | 0 vulnerabilidades, 0 security hotspots, Quality Gate aprobado (antes: 7 Menores de *taint analysis*, 4 arregladas y 3 falsos positivos justificados) | `docs/testing/evidencias/sonar/sonarcloud.txt` |
| Deploy de producción, desde afuera | `seguridad/verificar-deploy.sh` | 20 de 20: HTTPS con TLS 1.3, HSTS, cabeceras, sin actuator ni H2, solo puertos 22, 80 y 443 | `docs/testing/evidencias/deploy/` |

**Defectos que encontraron estas pruebas:** D-05 (cabeceras), D-12 y D-13 (CVE), D-15 (fuentes sin SRI),
D-18 (errores sin `type`), D-20 (consola de ActiveMQ), D-25 (500 con pedidos mal armados) y D-33
(log injection en el webhook de Mercado Pago, lo encontró SonarCloud). Todos cerrados salvo D-20, aceptado. Detalle en el [registro de defectos](registro-defectos.md).

Criterio de salida del plan: **0 High en ZAP y cada Medium justificada** → se cumple. **0 CVE críticas
o altas sin mitigar** → se cumple. **0 secretos sin justificar** → se cumple.

## 2. Pruebas propias: SEC-01 a SEC-12

`node seguridad/tests-seguridad.mjs` crea sus propios usuarios y prueba cada criterio contra la app
en Docker. Cada check imprime lo esperado y lo obtenido (ver `resultados.txt`). La evidencia guardada
es la última corrida (07/12, 01:41 hora de Argentina), sobre la versión final; dio lo mismo que las
anteriores, entre ellas la del clon limpio (06/12, 21:48) y la de los arreglos de D-27 y D-28 (22:06). D-28 (un pago inexistente le
daba a un cliente 404 y uno ajeno 403, lo que permitía saber qué ids existen) se arregló en esta
entrega: ahora los dos dan 403 (`docs/testing/evidencias/defectos/D-28-salida-despues-del-arreglo.txt`).

| Criterio | OWASP API 2023 | Qué se prueba | Checks | Resultado |
|---|---|---|---|---|
| SEC-01 | API2 Broken Authentication | Sin token, firma alterada, `alg: none`, otra clave, vencido, otro emisor (`iss`), refresh usado como access, rol inflado en el token | 10/10 | CUMPLE |
| SEC-02 | API4 Unrestricted Resource Consumption | 5 logins fallidos → el 6.º da 429 con `Retry-After`; otra IP no queda bloqueada; `X-Forwarded-For` falso no cambia la IP vista detrás de nginx | 4/4 | CUMPLE |
| SEC-03 | API5 Broken Function Level Authorization | Un cliente no lista usuarios, no toma tickets, no crea admins; el registro ignora `"rol": "ADMIN"`; el personal necesita contraseña fuerte | 9/9 | CUMPLE |
| SEC-04 | API1 Broken Object Level Authorization | Un cliente no ve los datos ni el pago de otro, no rechaza un pago ajeno y su listado de tickets no trae los de otros | 6/6 | CUMPLE |
| SEC-05 | API8 Security Misconfiguration | CSP, `X-Frame-Options`, `X-Content-Type-Options`, `Referrer-Policy` en el front y en la API (HSTS y redirección a https: "no aplica" sin TLS) | 3/3 | CUMPLE |
| SEC-06 | API8 Security Misconfiguration | JSON roto, id inválido, recurso inexistente y validación fallida: Problem Details (RFC 9457) sin stack traces ni clases internas | 8/8 | CUMPLE |
| SEC-07 | API1 BOLA | El chat de un ticket solo lo leen y escriben el cliente y el admin que lo tomó (ni otro cliente, ni otro admin, ni por la cola `chat.p2p`) | 6/6 | CUMPLE |
| SEC-08 | API8 / API10 Unsafe Consumption | Mensajes JMS con una clase no confiable, JSON roto o sin tipo van a la DLQ y el consumidor sigue; la consola del broker no acepta la clave por defecto | 3/4 | CUMPLE PARCIAL |
| SEC-09 | API2 / datos sensibles | Contraseñas con BCrypt (`{bcrypt}` + `$2a$`, 0 fuera de formato) y nunca en una respuesta | 6/6 | CUMPLE |
| SEC-10 | API8 / Ley 25.326 | Ni contraseñas, ni emails, ni tokens en los logs del backend | 3/3 | CUMPLE |
| SEC-11 | API5 BFLA | OPERADOR, FINANZAS y AUDITOR contra las funciones del panel que no son de su rol | 22/22 | CUMPLE |
| SEC-12 | API3 Broken Object Property Level Authorization | Campos de más se ignoran: al registrarse (`rol: SUPERADMIN`, `activo`, `id`), al contratar y al confirmar el pago (`precio`, `monto`, `estado`, `usuarioId`) | 3/3 | CUMPLE |

**SEC-08 parcial (D-20):** la consola web de ActiveMQ del `docker-compose.yml` de desarrollo acepta
`admin`/`admin`. Se acepta porque el compose de desarrollo tiene que levantar sin `.env` (condición G1),
el puerto 8161 solo escucha en `127.0.0.1` y en el servidor (`docker-compose.prod.yml`) la clave es
obligatoria desde el `.env`. La parte de mensajes, que es la que importa para la app, cumple: los
3 mensajes inválidos terminaron en la DLQ y un ticket legítimo posterior se procesó igual.

## 3. OWASP ZAP

`bash seguridad/zap.sh` corre ZAP en Docker dentro de la red del compose (le pega al nginx como un
navegador). No se apagó ninguna regla.

### 3.1 Front (baseline, pasivo)

| Riesgo | Alerta | Decisión |
|---|---|---|
| Medium | CSP: `style-src 'unsafe-inline'` | **Aceptada.** La API de Google Maps inserta estilos en línea en el mapa, y nginx sirve archivos estáticos, así que no puede generar un *nonce* por pedido. El riesgo que deja es inyección de CSS, no de scripts: `script-src` no tiene `'unsafe-inline'` ni `'unsafe-eval'`, y React escapa todo lo que muestra. |
| Low | Falta `Cross-Origin-Embedder-Policy` | **Aceptada.** `require-corp` obligaría a que las imágenes de Google Maps manden `Cross-Origin-Resource-Policy`, y no lo hacen: el mapa dejaría de verse. La app no usa nada que necesite aislamiento (`SharedArrayBuffer`). Sí se mandan COOP y CORP (D-15). |
| Info | Datos en `localStorage` | Lo que vio ZAP es la preferencia de fondo de la interfaz (`peoplebikes:fondo`). El token de sesión también se guarda ahí: lo mitigan la CSP sin scripts en línea y el access token de 15 minutos. Cookies `HttpOnly` quedan como mejora. |
| Info | Comentarios sospechosos, contenido cacheable, aplicación moderna | Informativas. El "comentario" es la palabra *todo* de un texto en castellano de la interfaz (ZAP busca `TODO`). El `index.html` se sirve con `no-cache` y los archivos con hash en el nombre se cachean un año a propósito. |

La primera corrida (antes de D-15) tenía otro Medium: la hoja de Google Fonts sin Subresource
Integrity. Se arregló sirviendo la fuente desde la propia app.

### 3.2 API (escaneo activo, autenticado como cliente)

El escaneo activo manda inyecciones (SQL, comandos, rutas, XSS), cuerpos rotos y métodos raros a los
113 endpoints del contrato OpenAPI, con el token de un cliente común: lo que importa es que un
cliente no pueda romper nada ni llegar a datos que no son suyos.

| Riesgo | Alerta | Decisión |
|---|---|---|
| High | SQL Injection (40018) en `POST /api/auth/register` y `POST /api/usuarios` | **Falso positivo, reproducido a mano.** La condición verdadera y la falsa (`' AND '1'='1` / `' AND '1'='2`, `' OR '1'='1`, `AND 1=1` / `AND 1=2`, `OR 1=1` / `OR 1=2` y las mismas con comillas dobles: cada corrida de ZAP usó una variante distinta, y la final usó comillas simples y `OR 1=1` sin comillas) devuelven exactamente la misma respuesta: 400 por validación del DNI o del email. No quedó ningún usuario con esos valores en la base. El registro y el alta consultan con `existsByEmail` / `existsByDni` de Spring Data (consultas con parámetros), y en `src/main` no hay SQL armado con datos de un pedido. Ver `falso-positivo-sqli.txt` (`bash seguridad/reproducir-sqli-zap.sh` lo repite). |
| Low | Error 5xx en `POST /api/pagos/{id}/checkout` | **Esperado.** Es el 503 "Mercado Pago no está configurado": en local la pasarela está en modo simulado. |
| Low | Content-Type inesperado | Rutas inventadas por ZAP (`/5986764725682194852`) que nginx responde con el `index.html` de la SPA, como corresponde a una app de una sola página. |
| Low | Timestamp Unix en `/api/auth/me` | Es la fecha de alta del propio usuario, que se le muestra a él. |
| Info | 627 respuestas 4xx | Es lo esperado: 401, 403, 404 y 400 ante pedidos que un cliente no puede hacer. Ninguna con stack trace. |

**Lo que encontró y se arregló (D-25):** en la primera corrida, un multipart roto a
`/api/migraciones` y `GET /api/tickets?=` daban 500 "error interno" (164 stack traces en el log en un
solo escaneo). Ahora dan 400. La corrida final no tiene ningún 500.

## 4. Dependencias (Trivy)

`bash seguridad/dependencias.sh` escanea las dos imágenes construidas (sistema operativo + el `.jar`
con todas las dependencias de Maven + nginx) y el `package-lock.json` del front. Se escanea lo
construido y no el `pom.xml` para no consultar Maven Central, que corta con 429.

| Qué | Antes (`trivy-antes/`) | Después (`trivy/`) | Cómo |
|---|---|---|---|
| Backend (Ubuntu 24.04 + `app.jar`) | 7 críticas, 14 altas | 0 | Spring Boot 4.1.0 → 4.1.3 (Tomcat 11.0.27, Spring 7.0.11, Jackson, cliente de ActiveMQ, driver de PostgreSQL) y base `17-jre-noble` |
| Front (nginx, Alpine 3.24) | 3 críticas, 77 altas | 0 | nginx 1.27 → 1.30 con `apk upgrade` |
| npm | 3 altas | 0 | react-router-dom 7.18.2 → 7.18.7 |

`.trivyignore` está vacío: no hay ninguna CVE exceptuada. El CI corre Trivy sobre el `.jar` y el
lockfile en cada push y corta el build con una crítica o alta nueva.

## 5. Secretos (gitleaks)

gitleaks revisa los 126 commits del historial de `julian-final` con sus reglas por defecto. Sin
excepciones encontró 5 hallazgos; los 5 se revisaron a mano y son falsos positivos
(`historial-sin-excepciones.json`). La primera revisión, con 52 commits, había encontrado los 3
primeros; el cuarto y el quinto entraron después, y el quinto lo encontró el CI en el primer push:

| Regla | Dónde | Qué es | Excepción en `.gitleaks.toml` |
|---|---|---|---|
| `generic-api-key` | `.env.example`, línea 15 | `JWT_SECRET=cambiar-por-una-clave...`: el valor de ejemplo que hay que reemplazar | Valores que empiezan con `cambiar-` |
| `curl-auth-user` | `docker-compose.prod.yml`, línea 61 | `curl -u admin:$${ACTIVEMQ_WEB_PASSWORD}`: referencia a una variable de entorno, el valor no está en el repo | Referencias `${VAR}` / `$${VAR}` |
| `generic-api-key` | `RolSuperadminTest.java`, línea 73 | `ClaveSegura12345`: contraseña de un usuario de prueba en una base H2 en memoria | Solo en `src/test/java/` y solo con la forma `ClaveSegura<números>` |
| `generic-api-key` | `AdminSeguridadTest.java`, línea 84 | Contraseña `ClaveSegura<números>` de un usuario de prueba, igual que la anterior | La misma excepción |
| `curl-auth-user` | `docs/testing/registro-defectos.md`, línea 122 (hoy 133) | `curl -u admin:admin`: los pasos de D-20, que documenta que la consola de ActiveMQ de desarrollo acepta la clave por defecto de la imagen, que es pública | Solo en ese archivo y solo el valor `admin:admin` |

Con la configuración, 0 hallazgos (`historial-con-config.json`). Las excepciones son lo más angostas
posible: la tercera y la cuarta exigen las dos condiciones (ruta **y** valor exacto). Ninguna clave real
(Mercado Pago, Google) estuvo nunca en el repo: se cargan desde el `.env`, que está en
`.gitignore`. El CI corre gitleaks sobre todo el historial en cada push.

## 6. Cabeceras y configuración

| Cabecera | Valor | Por qué |
|---|---|---|
| `Content-Security-Policy` (front) | `default-src 'self'; script-src 'self'` + Google Maps; `style-src 'self' 'unsafe-inline'`; `font-src 'self'`; `frame-ancestors 'none'` | Sin scripts en línea ni de terceros salvo Maps |
| `Content-Security-Policy` (API) | `default-src 'none'; frame-ancestors 'none'; sandbox` | Una respuesta JSON nunca tiene que ejecutar nada |
| `X-Frame-Options` | `DENY` | Clickjacking |
| `X-Content-Type-Options` | `nosniff` | El navegador no adivina tipos |
| `Referrer-Policy` | `strict-origin-when-cross-origin` | No filtra rutas con ids a terceros |
| `Cross-Origin-Opener-Policy` / `-Resource-Policy` | `same-origin` | Aislamiento de la ventana y de los archivos |
| `Strict-Transport-Security` | `max-age=31536000; includeSubDomains` | nginx la manda siempre, pero el navegador solo la respeta sobre HTTPS: se verificó en el servidor de producción (§10) |
| `Permissions-Policy` | cámara y ubicación solo para la app, micrófono para nadie | La cámara es para leer el QR de la bici |

Otros controles verificados: puertos de PostgreSQL, ActiveMQ, backend y pgAdmin solo en `127.0.0.1`;
el backend no confía en `X-Forwarded-For` que venga de afuera de nginx (SEC-02); el contenedor del
backend corre con un usuario sin privilegios (`spring`).

## 7. Análisis estático (SonarQube y SonarCloud)

SonarQube Community 26.12 en Docker, con el mismo `sonar-project.properties` que usa el CI para
SonarCloud. La primera pasada marcó 6 vulnerabilidades; la última, ninguna, y 0 security hotspots
(detalle de todas las reglas en `evidencias/sonar/resultado.txt`).

| Regla | Dónde | Qué se hizo |
|---|---|---|
| `java:S2077` (SQL armado con texto) ×2 | `ReporteNegocioRepository` (B) | Las consultas pasan a ser constantes fijas; los valores siguen yendo como parámetros |
| `java:S5301` (ActiveMQ confía en cualquier paquete) | `TopicoConfig` (A) | Deserializa solo los paquetes de los mensajes de la app: un mensaje con otra clase se rechaza |
| `java:S5998` (regex con recursión) ×2 | `GatewayIA` (A) | Cuantificadores posesivos. Un texto de 200.000 caracteres desbordaba la pila (test `GatewayIATest#unTextoEnormeNoDesbordaLaPila`). No se registró como defecto: no se mostró que un usuario pudiera mandar un texto así. Ese código ya no está: se quitó con la funcionalidad de IA |
| `java:S2077` ×2 | `SincronizadorChecksDeEnums` (A) | **Falso positivo**, `NOSONAR` con la razón en el código: el DDL se arma con los nombres de los enums del código, nunca con datos de un pedido |
| `java:S4502` (CSRF apagado) | `SecurityConfig` (A) | **Falso positivo**, `NOSONAR` con la razón en el código: la API no usa cookies de sesión; el token va en el header `Authorization`, que otro sitio no puede poner |

**SonarCloud.** El CI analiza cada push con SonarCloud y falla si no pasa el Quality Gate. SonarCloud
hace *taint analysis* (sigue los datos desde el pedido hasta donde se usan), que la edición
Community no tiene. La primera corrida encontró 7 vulnerabilidades Menores que el análisis local no
podía ver; la última da 0 vulnerabilidades y 0 security hotspots (el CSRF no apareció como hotspot):

| Regla | Dónde | Qué se hizo |
|---|---|---|
| `javasecurity:S5145` (log injection) ×2 | Webhook de Mercado Pago, `MercadoPagoController` y `MercadoPagoService` (A) | **Arreglado.** El id del pago llega en un pedido público y, con Mercado Pago configurado, se escribía tal cual (incluso con la firma inválida): con `\r\n` se podía inventar una línea del log, por ejemplo "pago confirmado" (D-33, Menor). Ahora va sin saltos de línea. `MercadoPagoControllerTest` y `MercadoPagoServiceTest` fallan sin el arreglo |
| `tssecurity:S8475` (browser storage poisoning) ×2 | `frontend/src/api/client.ts` (A) | **Arreglado.** Solo se guardan en `localStorage` tokens con forma de JWT; si el login o el refresh devuelven otra cosa, no se guarda nada |
| `javasecurity:S5145` | Log de la exportación CSV, `ReporteController` (B) | Área y tabla ya estaban validadas antes del log; igual se escriben sin saltos de línea (test en `ReporteControllerTest`). Lo que quedó marcado es el id del usuario: falso positivo, ver la fila siguiente |
| `javasecurity:S5145` ×3 | Logs de auditoría de la exportación CSV, del alta de usuarios y de la migración (B) | **Falso positivo**, `NOSONAR` con la razón en el código: escriben `principal.getId()`, el id numérico del usuario autenticado, que arma el servidor desde el JWT validado. SonarCloud toma como entrada del usuario todo parámetro del controller, incluido `@AuthenticationPrincipal` |

## 8. Riesgos aceptados

| Riesgo | Por qué se acepta | Mitigación |
|---|---|---|
| Consola de ActiveMQ con `admin`/`admin` en desarrollo (D-20) | El compose de desarrollo tiene que levantar sin `.env` | Solo `127.0.0.1`; en el servidor la clave es obligatoria |
| `style-src 'unsafe-inline'` | Google Maps lo necesita | Sin scripts en línea; React escapa la salida |
| Token en `localStorage` | Arquitectura de SPA con JWT | CSP estricta en scripts, access token de 15 min; el refresh se rechaza si la cuenta se desactiva; solo se guardan valores con forma de JWT |
| Claves de desarrollo por defecto (JWT, base) | Que levante sin `.env` | `docker-compose.prod.yml` exige todas desde el `.env` |

## 9. Cómo repetir todo

Con la app levantada (`docker compose up --build`):

```
node seguridad/tests-seguridad.mjs
bash seguridad/zap.sh
bash seguridad/dependencias.sh
docker run --rm -v "$PWD":/repo zricethezav/gitleaks:v8.30.1 git /repo --config /repo/.gitleaks.toml
```

SonarQube local: los comandos están al principio de `docs/testing/evidencias/sonar/resultado.txt`.
SonarCloud corre solo en el CI. El deploy de producción, desde cualquier máquina:

```
PYTHON=/opt/homebrew/bin/python3.11 bash seguridad/verificar-deploy.sh peoplebikes.autoplants.com.ar 216.151.165.223
```

Detalle de cada script en [seguridad/README.md](../../seguridad/README.md).

## 10. Deploy de producción

La app está desplegada en https://peoplebikes.autoplants.com.ar (VPS con Ubuntu 26.04, Docker y
`docker-compose.prod.yml`: Caddy con certificado de Let's Encrypt, y solo Caddy publica puertos).
`seguridad/verificar-deploy.sh` la revisa desde afuera, sin iniciar sesión ni crear datos. Sobre el
deploy final (07/12 01:48, commit `e0ff87c`, el mismo que pasó el CI) dio **20 de 20**
(`docs/testing/evidencias/deploy/verificacion.txt`):

- El dominio apunta al servidor, HTTP redirige a HTTPS (308), certificado válido de Let's Encrypt con
  89 días de vigencia, TLS 1.3. Esto es lo que SEC-05 no podía probar en local, sin TLS.
- HSTS de un año, CSP sin scripts en línea ni `eval`, `nosniff`, `X-Frame-Options: DENY` y
  `frame-ancestors 'none'`, `Referrer-Policy`, `Permissions-Policy`, y el servidor no dice su versión.
- Sin sesión, la API pide token (401 Problem Details) y un pedido mal armado da 400 sin stack trace;
  `/actuator/env`, `/actuator/heapdump` y `/h2-console` no llegan a nada.
- De 23 puertos probados (base, broker, backend, consolas, pgAdmin) solo responden 22, 80 y 443; el
  firewall (ufw) deja pasar solo esos.

El `.env` del servidor tiene claves propias generadas al azar (base, broker, JWT) y no está en el repo.

# Pruebas de seguridad

Todo corre contra la app levantada con `docker compose up --build` y deja la evidencia en
`seguridad/evidencias/`. El análisis completo (qué se encontró, qué se arregló y qué queda aceptado)
está en [docs/testing/informe-seguridad.md](../docs/testing/informe-seguridad.md).

| Qué | Comando | Evidencia |
|---|---|---|
| Pruebas propias SEC-01 a SEC-12 (OWASP API Top 10) | `node seguridad/tests-seguridad.mjs` | `evidencias/final/resultados.txt` y `.json` |
| ZAP pasivo sobre el front + activo sobre la API como cliente | `bash seguridad/zap.sh` | `evidencias/zap/` |
| Dependencias con CVE críticas o altas (Trivy) | `bash seguridad/dependencias.sh` | `evidencias/trivy/` (antes de arreglar: `evidencias/trivy-antes/`) |
| Secretos en todo el historial (gitleaks) | ver el [README](../README.md#pruebas) | `docs/testing/evidencias/gitleaks/` |
| Reproducir a mano el High de SQL Injection de ZAP (falso positivo) | `bash seguridad/reproducir-sqli-zap.sh` | `evidencias/zap/falso-positivo-sqli.txt` |
| Deploy de producción desde afuera, sin sesión (HTTPS, TLS, cabeceras, puertos) | `bash seguridad/verificar-deploy.sh <dominio> <ip>` | `docs/testing/evidencias/deploy/verificacion.txt` |

## tests-seguridad.mjs

Script de Node (18 o más, sin dependencias) que arma sus propios usuarios `sec-*@grupo3.test`
y prueba cada criterio con pedidos HTTP reales. Cada check imprime lo esperado y lo obtenido, y
al final un resumen por criterio (CUMPLE, CUMPLE PARCIAL o NO CUMPLE).

| Criterio | Qué prueba |
|---|---|
| SEC-01 | Tokens: sin token, firma alterada, `alg: none`, otra clave, vencido, otro emisor, refresh como access |
| SEC-02 | Fuerza bruta: el login se bloquea tras N intentos fallidos por IP |
| SEC-03 | Funciones de admin (incluido crear admins) solo para ADMIN |
| SEC-04 | BOLA: un cliente no ve ni paga lo de otro |
| SEC-05 | Cabeceras de seguridad (CSP, X-Frame-Options, nosniff, Referrer-Policy; HSTS solo con TLS) |
| SEC-06 | Errores en formato RFC 9457, sin stack traces ni datos internos |
| SEC-07 | Chat de tickets: solo leen y escriben los participantes |
| SEC-08 | Mensajes JMS ajenos o malformados se descartan sin tirar al consumidor; la consola del broker no acepta la clave por defecto |
| SEC-09 | Contraseñas con BCrypt y nunca en las respuestas |
| SEC-10 | Datos personales y contraseñas fuera de los logs |
| SEC-11 | BFLA: cada rol del panel (OPERADOR, FINANZAS, AUDITOR) solo entra a lo suyo |
| SEC-12 | Mass assignment al contratar y pagar: los campos de más se ignoran |

Variables útiles: `PUERTO_WEB` (si la app no está en el 80), `SALIDA_SEGURIDAD` (otra carpeta de
evidencia). `node seguridad/tests-seguridad.mjs --limpiar` da de baja los usuarios de prueba.

Contra el servidor con HTTPS: `WEB=https://<dominio> node seguridad/tests-seguridad.mjs`. Ahí
también se verifican HSTS y la redirección de http a https (en local quedan como "no aplica").

## zap.sh

Corre OWASP ZAP 2.17.1 en Docker, dentro de la red del compose:

1. **baseline:** recorre el front con la araña y hace un escaneo pasivo (no ataca).
2. **api:** escaneo activo de todos los endpoints del contrato OpenAPI (`/api/docs`), con el token
   de un cliente recién registrado. Se corta a los 12 minutos porque el token dura 15.

No se apaga ninguna regla de ZAP. Cada alerta Medium o Low que queda está justificada en el
informe de seguridad.

## Lo que no se prueba acá

- **TLS y HSTS:** en local no hay HTTPS. Se verifican en el servidor ([DEPLOY.md](../DEPLOY.md)).
- **Consola de ActiveMQ con `admin`/`admin`:** el `docker-compose.yml` de desarrollo la deja así y
  solo la expone en `127.0.0.1`. En el servidor la clave sale del `.env`. SEC-08 lo marca como parcial.

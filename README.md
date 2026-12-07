# PeopleBikes

Sistema de bicicletas compartidas (estilo EcoBici): planes, viajes con QR, estaciones,
pagos con Mercado Pago, tickets de soporte y panel de administración.

Desarrollo de Aplicaciones II · Grupo 3 · Agustín Jorge Pulido y Julián Argentino Mauro

---

## Levantar todo con un comando

Requisitos: **Docker** con Compose v2 (Docker Desktop en Windows o Mac) y **Git**.
Nada más: ni Java, ni Node, ni archivo `.env`.

```
git clone https://github.com/JulianMauro/PeopleBikes.git
cd PeopleBikes
docker compose up --build
```

La primera vez tarda entre 3 y 6 minutos (descarga imágenes y compila). Está lista cuando
el log muestra `mediconecta-frontend` iniciado y `http://localhost` abre la pantalla de ingreso.

| Qué | Dónde |
|---|---|
| **Aplicación** | http://localhost |
| Admin de desarrollo | `admin@mediconecta.com` / `admin1234` |
| Contrato de la API (OpenAPI 3, JSON) | http://localhost/api/docs |
| Mock SOAP del registro municipal (WSDL) | http://localhost:8090/habilitaciones?wsdl |
| Consola de ActiveMQ | http://localhost:8161 (`admin` / `admin`) |
| pgAdmin | http://localhost:5050 |

El comando levanta 6 contenedores: PostgreSQL, ActiveMQ, el mock SOAP (`legado`), el backend
Spring Boot, el front (nginx) y pgAdmin. Mercado Pago queda en **modo simulado**: el botón
*Pagar* confirma sin salir de la app. Todos los puertos quedan solo en `127.0.0.1`.

- **Puerto 80 ocupado:** `PUERTO_WEB=8081 docker compose up --build` y la app queda en http://localhost:8081.
- **Datos de ejemplo** (opcional, con la app levantada y Node instalado): `node docker/datos-clase.mjs`
  crea 4 estaciones, 20 bicis y un plan sin costo.
- **Apagar:** `docker compose down` (los datos quedan). Para empezar de cero: `docker compose down -v`.

Las claves por defecto son **solo para desarrollo**. Para un servidor real ver [DEPLOY.md](DEPLOY.md).

---

## Pruebas

| Qué | Comando | Resultado |
|---|---|---|
| Tests del backend (unitarios + integración) y cobertura | `./mvnw verify` (Windows: `.\mvnw.cmd verify`) | `target/site/jacoco/index.html` |
| Mutation testing (PIT) | `./mvnw test-compile org.pitest:pitest-maven:mutationCoverage` | `target/pit-reports/index.html` |
| E2E (Playwright, 5 escenarios) | `cd e2e && npm ci && npx playwright install chromium && npx playwright test` | `e2e/playwright-report/` |
| Carga (k6, 50 usuarios, 5 min) | `bash carga/correr.sh` | `carga/resultados/` |
| Responsive (15 pantallas a 360, 768 y 1280 px) | `cd e2e && npx playwright test -c responsive.config.ts` | salida en consola; última corrida en `docs/testing/evidencias/ejecucion/responsive.txt` |
| Lighthouse (las mismas 15 pantallas, celular y escritorio) | `cd e2e && npx playwright test -c lighthouse.config.ts` | `e2e/test-results/lighthouse/` y `docs/testing/evidencias/lighthouse/` |
| Análisis estático (SonarQube local, sin cuenta) | ver [resultado.txt](docs/testing/evidencias/sonar/resultado.txt) | `docs/testing/evidencias/sonar/` |
| Deploy de producción, desde afuera | `bash seguridad/verificar-deploy.sh <dominio> <ip>` | `docs/testing/evidencias/deploy/` |
| API con Postman / Newman | `bash postman/correr.sh` | `postman/resultados/` |
| Secretos en todo el historial | `docker run --rm -v "$PWD":/repo zricethezav/gitleaks:v8.30.1 git /repo --config /repo/.gitleaks.toml` | — |
| Dependencias (Trivy) | `bash seguridad/dependencias.sh` | `seguridad/evidencias/trivy/` |
| Seguridad (ZAP y pruebas propias) | ver [seguridad/README.md](seguridad/README.md) | `seguridad/evidencias/` |

Los tests del backend usan Java 17 y no necesitan Docker (base H2 en memoria y un ActiveMQ embebido).

**CI:** [.github/workflows/ci.yml](.github/workflows/ci.yml) corre en cada push, PR y tag: tests y
cobertura del backend, SonarCloud, lint y build del front, gitleaks, Trivy y los E2E contra la app
levantada con el mismo `docker compose up --build`.

---

## Documentación

| Documento | Contenido |
|---|---|
| [docs/testing/](docs/testing/) | Plan de pruebas, historias de usuario, casos, matriz de trazabilidad, informe de ejecución, registro de defectos, informe de seguridad, declaración de uso de IA y lecciones aprendidas |
| [MANUAL-USUARIO.md](MANUAL-USUARIO.md) | Manual de usuario (cliente y panel admin) |
| [DOCUMENTACION.md](DOCUMENTACION.md) · [COMPONENTES.md](COMPONENTES.md) · [MODULOS.md](MODULOS.md) | Arquitectura, componentes e interfaces |
| [patrones.md](patrones.md) · [docs/arquitectura/stateful-stateless.md](docs/arquitectura/stateful-stateless.md) | Patrones y justificación stateful / stateless |
| [PASARELA-MERCADOPAGO.md](PASARELA-MERCADOPAGO.md) | Pagos reales con Mercado Pago (opcional) |
| [GUIA-CLASE.md](GUIA-CLASE.md) | Abrir la app a los celulares de la clase |
| [DEPLOY.md](DEPLOY.md) | Subirla a un servidor con HTTPS |

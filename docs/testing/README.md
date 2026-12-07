# Documentos del QA · PeopleBikes

Grupo 3 · Entrega final 07/12/2026. Los números entre paréntesis son los de la tabla de status.

| Documento | Qué tiene |
|---|---|
| [plan-de-pruebas.md](plan-de-pruebas.md) (41) | Alcance, niveles, herramientas, criterios de entrada y salida, riesgos |
| [historias-de-usuario.md](historias-de-usuario.md) (40) | Historias con criterios Dado / Cuando / Entonces y prioridad MoSCoW |
| [casos-de-prueba.md](casos-de-prueba.md) (43) | Casos por historia, con el tipo (positivo, negativo, borde) y el test que lo automatiza |
| [matriz-trazabilidad.md](matriz-trazabilidad.md) (42) | Historia → criterio → caso → test → resultado |
| [informe-ejecucion.md](informe-ejecucion.md) (44) | Resultados de todas las corridas: tests, cobertura, mutation, E2E, carga, seguridad, contrato |
| [registro-defectos.md](registro-defectos.md) (45) | Los defectos encontrados, con severidad, estado y el commit que los arregla |
| [informe-seguridad.md](informe-seguridad.md) (30, 31, 32, 46) | SEC-01 a SEC-12, ZAP, Trivy, gitleaks y riesgos aceptados |
| [declaracion-ia.md](declaracion-ia.md) (47) | Qué IA se usó, para qué, qué se aceptó y qué se corrigió |
| [lecciones-aprendidas.md](lecciones-aprendidas.md) (48) | Tres defectos que se detectaron tarde y qué los hubiera atrapado |
| [para-la-defensa.md](para-la-defensa.md) | Guía de estudio: qué prueba cada cosa y cómo mostrar que un test sirve |

## Dónde está la evidencia

| Qué | Dónde | Cómo se repite |
|---|---|---|
| Tests del backend y cobertura | `docs/testing/evidencias/ejecucion/` (resumen de las 3 corridas y `jacoco.csv`); el reporte HTML se genera en `target/site/jacoco/` | `bash ./mvnw verify` |
| Mutation (PIT) | `docs/testing/evidencias/ejecucion/pit-*` ; el reporte HTML se genera en `target/pit-reports/` | `bash ./mvnw test-compile org.pitest:pitest-maven:mutationCoverage` |
| E2E | `docs/testing/evidencias/ejecucion/e2e-corrida-*.txt` | `cd e2e && npm ci && npx playwright test` con la app levantada |
| Responsive (360, 768 y 1280 px) | `docs/testing/evidencias/ejecucion/responsive*.txt` | `cd e2e && npx playwright test -c responsive.config.ts` con la app levantada |
| Lighthouse (15 pantallas, celular y escritorio, con sesión) | `docs/testing/evidencias/lighthouse/` (`resumen.md` y `resultados.json` de la corrida final, `antes-de-los-arreglos.*`, el test en rojo contra el build anterior); los informes HTML se generan en `e2e/test-results/lighthouse/` | `cd e2e && npx playwright test -c lighthouse.config.ts` con la app levantada |
| Análisis estático (SonarQube local y SonarCloud) | `docs/testing/evidencias/sonar/` (`primera-pasada.csv` y `resultado.txt` de SonarQube local, con los comandos; `sonarcloud.txt` del CI) | ver `resultado.txt`; SonarCloud corre solo en el CI |
| Deploy de producción | `docs/testing/evidencias/deploy/` (`despliegue.txt` y `verificacion.txt`) | `bash seguridad/verificar-deploy.sh peoplebikes.autoplants.com.ar 216.151.165.223` |
| README desde un clon limpio | `docs/testing/evidencias/ejecucion/clon-limpio.txt` | los pasos del [README](../../README.md) |
| Defectos reproducidos por HTTP (D-27, D-28), antes y después del arreglo, y tests en rojo antes del arreglo (D-27, D-28, D-30, D-33) | `docs/testing/evidencias/defectos/` (`*-salida.txt` antes, `*-despues-del-arreglo.txt` después, `*-test-antes-del-arreglo.txt` el test del backend en rojo) | `bash docs/testing/evidencias/defectos/<script>.sh` con la app levantada |
| Carga | `carga/resultados/` | `bash carga/correr.sh` |
| Seguridad | `seguridad/evidencias/` | ver [seguridad/README.md](../../seguridad/README.md) |
| Secretos (gitleaks) | `docs/testing/evidencias/gitleaks/` | ver [informe-seguridad.md](informe-seguridad.md) |
| Contrato (Postman) | `postman/resultados/` | `bash postman/correr.sh` |

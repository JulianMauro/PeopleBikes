# Informe de ejecución de pruebas (punto 44)

PeopleBikes · Grupo 3 · Entrega final 07/12/2026 · Rama `julian-final`

Resultados de todas las pruebas del [plan](plan-de-pruebas.md), corridas el 06/12/2026 (hora de
Argentina). El §2 dice sobre qué build corrió cada una. Cada número sale de una corrida con su salida guardada en el repo;
la columna **Evidencia** dice dónde.

## 1. Resumen y criterios de salida

| Criterio de salida (plan §6) | Umbral | Resultado | ¿Cumple? |
|---|---|---|---|
| Defectos abiertos | 0 Bloqueantes, 0 Críticos, 3 Mayores o menos con workaround | 0 Bloqueantes, 0 Críticos, 0 Mayores, 2 Menores (D-20 aceptado, D-26) | **Sí** |
| Historias | 100 % ejecutadas; 95 % o más de los criterios pasados; ningún Must fallado | 76 de 76 ejecutados y pasan (100 %). HU-05.3 y HU-13.6 fallaban por D-28 y D-27 (Parte A); se arreglaron | **Sí** |
| Tests automatizados | 100 % en verde, sin inestables (3 corridas iguales) | Backend 869 de 869 (1 salteado a propósito), 3 corridas iguales; E2E 5 de 5, 3 corridas iguales | **Sí** (falta la corrida del CI en GitHub, ver §9) |
| Cobertura de la capa de negocio | 80 % de líneas y 70 % de ramas | 96,3 % y 90,5 % | **Sí** |
| Mutation score | 60 % o más | 87,7 % | **Sí** |
| Carga | p95 < 500 ms y < 1 % de errores, 50 usuarios, 5 min | p95 149,8 ms, 0,00 % de errores | **Sí** |
| ZAP | 0 High; cada Medium justificada | 0 High reales (1 falso positivo reproducido); 1 Medium justificada | **Sí** |
| Dependencias | 0 CVE críticas o altas sin mitigar | 0 | **Sí** |
| Secretos | 0 hallazgos de gitleaks sin justificar | 0 (3 falsos positivos revisados y exceptuados) | **Sí** |
| Sonar | Quality Gate aprobado | Sin corrida: falta la cuenta y el token (ver §9) | **Pendiente** |

**Veredicto:** la versión cumple todos los criterios de salida que se pudieron correr. Falta **CI y
Sonar**: todavía no corrieron en GitHub, porque la rama no se subió (§9).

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
| App bajo prueba | `docker compose up --build` desde un **clon limpio** de `julian-final`, sin `.env` y sin caché de build (`evidencias/ejecucion/clon-limpio.txt`). Después de Postman y k6 se reconstruyó solo el front con el arreglo de D-29 (una regla CSS), y sobre ese build corrieron responsive y una primera vuelta de E2E y SEC. Al final se reconstruyó solo el backend con los arreglos de D-27 y D-28, y sobre ese build se repitieron E2E (3 veces), Postman, SEC y los scripts de D-27 y D-28. k6, ZAP, Trivy y responsive no se repitieron: ver §6 y §7 |

## 3. Tests del backend

`bash ./mvnw -B verify`, tres veces seguidas, con los arreglos de D-27 y D-28:

| Corrida | Tests | Fallas | Errores | Salteados | Duración | Evidencia |
|---|---|---|---|---|---|---|
| 1 | 869 | 0 | 0 | 1 | 1:10 min | `evidencias/ejecucion/backend-corrida-1.txt` |
| 2 | 869 | 0 | 0 | 1 | 1:12 min | `evidencias/ejecucion/backend-corrida-2.txt` |
| 3 | 869 | 0 | 0 | 1 | 1:12 min | `evidencias/ejecucion/backend-corrida-3.txt` |

El salteado es `SugerenciaEnVivoTest`: prueba la IA real y solo corre con una clave cargada.
Tres corridas iguales: **sin tests inestables**, tampoco el de concurrencia de D-27
(`TomarTicketConcurrenteTest`). Antes de los arreglos eran 865 tests, también 3 corridas iguales. El defecto D-10 (un test que dependía del orden de
ejecución) se encontró y cerró antes de estas corridas.

### Cobertura (JaCoCo)

| Alcance | Líneas | Ramas | Al empezar |
|---|---|---|---|
| Capa de negocio (`modulos/*/service`) | **96,3 %** | **90,5 %** | 67,0 % y 55,4 % |
| Todo el backend | 90,1 % | 79,2 % | 70,4 % y 54,7 % |

Datos: `evidencias/ejecucion/jacoco.csv` (el reporte HTML se genera en `target/site/jacoco/`). El piso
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
6 min 18 s. Con los arreglos de D-27 y D-28 aparecieron 3 mutantes nuevos en `pago` y `tickets`, y los
3 se detectan.

`auth` no tenía tests propios y daba 2 de 8; se agregó `AuthServiceTest` y quedó en 8 de 8 (ahora
también en la corrida completa). Entre dos corridas el total puede variar en 1 o 2 mutantes, los que
terminan por *timeout*.

## 4. E2E (Playwright)

5 escenarios contra la app con los arreglos de D-27 y D-28 (`cd e2e && npx playwright test`), tres
veces seguidas:

| Corrida | Resultado | Duración | Evidencia |
|---|---|---|---|
| 1 | 5 de 5 | 11,2 s | `evidencias/ejecucion/e2e-corrida-1.txt` |
| 2 | 5 de 5 | 11,1 s | `evidencias/ejecucion/e2e-corrida-2.txt` |
| 3 | 5 de 5 | 11,2 s | `evidencias/ejecucion/e2e-corrida-3.txt` |

Sobre los builds anteriores también se corrieron 3 veces cada uno, con el mismo resultado: antes del
arreglo de D-29 (5 de 5 en 11,7, 11,0 y 10,9 s) y después (11,2, 11,1 y 11,2 s).

Escenarios: registro e ingreso; contratar y pagar un plan; sacar y devolver una bici; ticket que toma un
admin; un admin crea una estación. Cada corrida crea sus propios datos por la API.

## 5. API y contrato (Postman + Newman)

`bash postman/correr.sh` contra el nginx del compose, con los arreglos de D-27 y D-28: **38 pedidos,
135 verificaciones, 0 fallas** (`postman/resultados/salida.txt` y `junit.xml`). Sobre el build anterior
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
| todos (carga) | 149,8 ms | 5,0 ms | 743,8 ms | Cumple |
| login | 206,5 ms | 116,9 ms | 743,8 ms | Cumple |
| estaciones | 6,5 ms | 2,3 ms | 328,2 ms | Cumple |
| iniciar viaje | 8,5 ms | 4,8 ms | 360,8 ms | Cumple |
| finalizar viaje | 12,1 ms | 4,8 ms | 164,0 ms | Cumple |

Errores HTTP: **0,00 %** (0 de 19.623 pedidos; meta < 1 %). 19.623 pedidos en total (62,1 por segundo) y 4.800 sesiones completas. Terminó el 06/12 a las 21:44 (hora de Argentina) sobre la app del clon limpio. Una corrida anterior, sobre el build previo, dio lo mismo (p95 149,1 ms, 0 errores). No se repitió
después de D-27 y D-28: la carga no toma tickets ni busca pagos, que es lo único que cambió.

El login es el más lento a propósito: BCrypt cuesta lo mismo para un atacante que prueba claves.

## 7. Seguridad

Detalle en el [informe de seguridad](informe-seguridad.md).

| Prueba | Resultado | Evidencia |
|---|---|---|
| SEC-01 a SEC-12 (script propio, contra la app con los arreglos de D-27 y D-28; antes había dado lo mismo) | 11 CUMPLEN y 1 CUMPLE PARCIAL (SEC-08, por D-20) · 83 de 84 checks | `seguridad/evidencias/final/` |
| ZAP baseline (front) | 0 High · 1 Medium · 1 Low, justificadas | `seguridad/evidencias/zap/baseline.*` |
| ZAP API scan (activo, como cliente) | 0 vulnerabilidades reales; 1 High falso positivo, reproducido | `seguridad/evidencias/zap/api.*` |
| Trivy (imágenes y npm) | 0 CVE críticas o altas (antes: 104) | `seguridad/evidencias/trivy/` |
| gitleaks (todo el historial) | 0 hallazgos (3 falsos positivos exceptuados) | `docs/testing/evidencias/gitleaks/` |

ZAP y Trivy corrieron a las 21:04 y 21:05 sobre las imágenes construidas a las 21:02 (commit `ce73e4c`).
Después de ese build cambiaron una regla CSS (D-29) y tres archivos del backend (D-27 y D-28:
`TicketService`, `TicketRepository` y `PagoService`); no cambiaron dependencias, `Dockerfile` ni
imágenes base, así que Trivy daría lo mismo. ZAP no se repitió sobre esos cambios. El primer
escaneo activo de ZAP fue el que encontró D-25; en el último, el único 5xx es el 503 esperado de Mercado
Pago en modo simulado.

## 8. Front

| Prueba | Resultado | Evidencia |
|---|---|---|
| Lint (`npm run lint -- --deny-warnings`) | 0 avisos, 0 errores (al empezar: 15 avisos, D-08) | `evidencias/ejecucion/lint-front.txt` |
| Build (`tsc -b && vite build`, dentro de la imagen) | OK, 933 módulos | `evidencias/ejecucion/clon-limpio.txt` |
| Responsive (`npx playwright test -c responsive.config.ts`): 15 pantallas a 360, 768 y 1280 px, ninguna se desplaza a lo ancho | 9 de 9 después del arreglo de D-29; antes, 2 de 9 fallaban | `evidencias/ejecucion/responsive.txt` y `responsive-antes-de-D-29.txt` |

## 9. Lo que no se pudo ejecutar

| Qué | Por qué | Qué falta |
|---|---|---|
| CI en GitHub Actions | La rama `julian-final` todavía no se subió | Subirla y abrir el PR: el workflow corre todo lo de arriba |
| SonarCloud | Falta crear la cuenta y cargar el token `SONAR_TOKEN` como *secret* del repo (solo puede hacerlo quien administra el repo) | Con el token, el paso de Sonar del CI corre solo |
| Lighthouse (punto 38) | No se llegó a correr; el responsive sí (§8) | Correr Lighthouse sobre `http://localhost` y buscar 90 o más en accesibilidad |

## 10. Defectos

29 encontrados, 27 cerrados, 2 abiertos. Detalle en el [registro de defectos](registro-defectos.md).

| | Bloqueante | Crítica | Mayor | Menor | Total |
|---|---|---|---|---|---|
| Encontrados | 1 | 3 | 12 | 13 | 29 |
| Cerrados | 1 | 3 | 12 | 11 | 27 |
| Abiertos | 0 | 0 | 0 | 2 | 2 |

Abiertos: D-20 (Menor, aceptado: consola de ActiveMQ de desarrollo con `admin`/`admin`) y D-26 (Menor,
contrato OpenAPI, Parte A: se registró sin tocar su código y hay que avisarle a su responsable).
D-27 y D-28, también de la Parte A, se cerraron en esta entrega: `TicketService.tomar` bloquea la fila
del ticket, y a un cliente un pago inexistente le responde el mismo 403 que uno ajeno. Los scripts HTTP
que los reproducían dan ahora 0 de 25 con los dos admins en 200 y 403 en los cuatro pedidos de D-28
(`docs/testing/evidencias/defectos/*-despues-del-arreglo.txt`).

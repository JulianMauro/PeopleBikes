# Lecciones aprendidas

PeopleBikes · Grupo 3 · Entrega final 07/12/2026

Cuatro defectos que se detectaron tarde: por qué no se vieron antes y qué prueba los hubiera atrapado
a tiempo. Los cuatro están en el [registro de defectos](registro-defectos.md).

## 1. D-11 · La app no levantaba en una Mac con Apple Silicon (Bloqueante)

**Qué pasó.** `docker compose up --build` cortaba al construir el backend con
`no match for platform in manifest`. La imagen base (`eclipse-temurin:17-jre-alpine`) solo se publica
para procesadores Intel/AMD (amd64), y las Mac M1/M2/M3 son ARM.

**Por qué no se vio.** Nadie la había levantado todavía en una Mac con Apple Silicon, y el CI corre en
amd64. Se descubrió el último fin de semana, al levantar todo desde cero en una Mac. Si le tocaba al docente con una Mac, era la condición G1 (la app tiene que
levantar) y la entrega no se evaluaba.

**Qué lo hubiera atrapado.** Un build de las imágenes para las dos arquitecturas en el CI
(`docker buildx build --platform linux/amd64,linux/arm64`), o la regla de probar el README desde un
clon limpio en al menos dos máquinas distintas antes de cada entrega.

**Qué cambiamos.** Base `17-jre-noble`, que es multiplataforma, y la prueba desde clon limpio quedó
en el plan como criterio de entrada.

## 2. D-22 y D-23 · Bicis que salían del taller con la orden abierta (Mayor)

**Qué pasó.** Una bici EN_REPARACION tiene una orden de taller abierta. Pero el traslado en lote la
podía sacar del almacén a una estación (quedaba DISPONIBLE en la calle), y el cambio manual de estado
la podía pasar a DESACTIVADA. En los dos casos la orden quedaba abierta para siempre y el reporte de
taller mostraba bicis "en reparación" que ya no lo estaban.

**Por qué no se vio.** El módulo de mantenimiento se agregó después del traslado y del cambio manual
de estado, y cada módulo tenía tests propios que pasaban. Nadie probó la **regla que cruza los
módulos**: "una bici sale del taller solo cerrando su orden". Peor: el primer test que se escribió para
el traslado (generado con IA a partir del código) movía una bici EN_REPARACION y lo daba por bueno,
porque describía lo que el código hacía, no lo que tenía que hacer.

**Qué lo hubiera atrapado.** Tests escritos desde los criterios de las historias y no desde el código,
con la matriz de trazabilidad armada antes de escribirlos; y un test de invariante sobre la máquina de
estados de la bici: "toda bici EN_REPARACION tiene exactamente una orden abierta, y ninguna otra la
tiene", corrido después de cada operación que cambia el estado.

**Qué cambiamos.** El traslado y el cambio manual dan 409 mientras haya una orden abierta, con tests que
fallan sin el arreglo. La revisión de reglas entre módulos quedó en el plan de IA (revisión de cada PR).

## 3. D-25 · Un pedido mal armado daba 500 (Mayor)

**Qué pasó.** Un multipart roto a `/api/migraciones` o un `?=` en la URL de `/api/tickets` respondían
500 "error interno" y dejaban un stack trace en el log. En un solo escaneo hubo 164.

**Por qué no se vio.** Los tests de errores (`ProblemDetailsTest`) usan MockMvc, que arma los pedidos
ya parseados: nunca pasan por el parseo real de Tomcat. Y las pruebas manuales siempre se hicieron
desde el front, que manda pedidos bien formados. Lo encontró el escaneo activo de ZAP, el último día.

**Qué lo hubiera atrapado.** Un escaneo de la API con datos inválidos generados desde el contrato
(ZAP API scan o Schemathesis) en el CI desde el principio, contra la app levantada en Docker. Cualquier
500 en ese escaneo tendría que cortar el build.

**Qué cambiamos.** Los dos casos dan 400 en Problem Details (`PedidoMalArmadoTest`). La colección de
Postman tiene un caso con `?=`, y el plan de IA propone generar casos negativos desde el contrato para
todas las operaciones.

## 4. D-30 · El proceso de vencimientos repetía los avisos cada hora (Mayor)

**Qué pasó.** El proceso automático que vence las suscripciones corría cada hora, mandaba los avisos
"venció tu plan" y "tu plan vence", pero no guardaba el cambio de estado ni la marca del aviso. Cada
hora, los mismos avisos a los mismos clientes.

**Por qué no se vio.** El `@Scheduled` llamaba a `procesar()` dentro de la misma clase, y esa llamada no
pasa por el proxy de Spring: el `@Transactional` no se aplicaba. El test del service era unitario, con
los repositorios mockeados, y ahí no hay transacción. El botón del panel, que es lo que se probaba a
mano, sí funcionaba, porque entra por el proxy. Lo encontró SonarQube (regla `java:S2229`), corrido por
primera vez el último día.

**Qué lo hubiera atrapado.** SonarQube (o SonarCloud) en el CI desde el principio: la regla es BLOCKER y
apunta a la línea exacta. Y, para los procesos programados, un test de integración que corre el job
como lo corre el scheduler (base real, sin transacción en el test) dos veces seguidas.

**Qué cambiamos.** El `@Scheduled` pasó a una clase aparte que llama al service por el proxy, y
`VencimientoProgramadoTest` corre el job dos veces sobre H2: fallaba antes del arreglo.

## Lo que se repite

En los tres primeros, la prueba que faltaba era una que **mira el sistema desde afuera**: otra máquina,
otra combinación de módulos, otro cliente HTTP. En D-30 faltaba lo contrario, una herramienta que lea
el código sin correrlo. Los tests unitarios estaban en verde en los cuatro casos: todos probaban la
lógica con las dependencias reemplazadas, y el defecto estaba justo en cómo se conectan.

# Historias de usuario y criterios de aceptación (punto 40)

PeopleBikes · Grupo 3 · Entrega final 07/12/2026

Formato: cada historia tiene su prioridad **MoSCoW**, el actor, el valor que aporta y sus criterios en
**Gherkin** (Dado / Cuando / Entonces). Cada historia tiene al menos un camino feliz, uno alternativo y uno
de error. Las que dependen de un sistema externo (Mercado Pago, Google Geocoding, el broker ActiveMQ, el
registro municipal SOAP o la IA) suman un criterio de **falla del externo**.

Los criterios son medibles: dicen el código HTTP, el estado o el dato que se tiene que ver. El caso de
prueba de cada criterio está en [casos-de-prueba.md](casos-de-prueba.md) y su test en la
[matriz de trazabilidad](matriz-trazabilidad.md).

> **Origen.** Las historias se reescribieron para esta entrega a partir de las funciones de
> [ALCANCE.md](../../ALCANCE.md) (F-01 a F-59) y de lo que el sistema hace hoy. El proyecto no tiene
> usuarios reales: son historias plausibles, validadas contra el código y los tests, no relevadas con
> clientes.

| Prioridad | Significado | Historias |
|---|---|---|
| **Must** | Sin esto no hay producto: ningún criterio puede fallar | HU-01 a HU-07, HU-09, HU-11, HU-13 |
| **Should** | Importante, con alternativa manual si falla | HU-08, HU-10, HU-12, HU-15, HU-16 |
| **Could** | Suma valor, no bloquea | HU-14, HU-17, HU-18 |
| **Won't (esta entrega)** | Pedido y dejado afuera a propósito | Pago con tarjeta guardada; app móvil nativa; reservar una bici a futuro |

---

## HU-01 · Registrarme · Must

**Como** persona que quiere usar las bicis, **quiero** crear mi cuenta **para** poder contratar un plan.
Funciones: F-01.

```gherkin
Escenario: HU-01.1 Registro con datos válidos
  Dado que no tengo cuenta
  Cuando me registro con nombre, apellido, un email nuevo y una contraseña de 8 caracteres o más
  Entonces la cuenta se crea con rol CLIENTE, quedo con la sesión iniciada y veo la pantalla de inicio

Escenario: HU-01.2 Email repetido
  Dado que ya existe una cuenta con mi email
  Cuando intento registrarme con ese email
  Entonces recibo un 409 con el motivo y no se crea una segunda cuenta

Escenario: HU-01.3 Datos inválidos
  Dado que estoy en el formulario de registro
  Cuando mando un email mal escrito o una contraseña de menos de 8 caracteres
  Entonces recibo un 400 en formato Problem Details que dice qué campo está mal

Escenario: HU-01.4 Intento de elegir mi propio rol (mass assignment)
  Cuando me registro mandando además "rol": "ADMIN", "activo": false o un "id"
  Entonces esos campos se ignoran: la cuenta queda CLIENTE, activa y con un id nuevo
```

## HU-02 · Iniciar y cerrar sesión · Must

**Como** cliente o personal, **quiero** entrar con mi email y contraseña **para** usar mis funciones sin
que otro pueda hacerlo por mí. Funciones: F-02 a F-05.

```gherkin
Escenario: HU-02.1 Ingreso correcto
  Dado que tengo una cuenta activa
  Cuando ingreso con mi email y mi contraseña
  Entonces recibo un token de acceso y uno de renovación, y entro a la app

Escenario: HU-02.2 Contraseña incorrecta
  Cuando ingreso con una contraseña equivocada
  Entonces recibo un 401 que no dice si el email existe

Escenario: HU-02.3 Fuerza bruta
  Dado que desde una IP se fallaron 5 ingresos seguidos
  Cuando se intenta un sexto
  Entonces recibo un 429 con el header Retry-After, y otra IP no queda bloqueada

Escenario: HU-02.4 Token manipulado o vencido
  Cuando llamo a la API con un token vencido, con la firma alterada, con alg "none" o de otro emisor
  Entonces recibo un 401 y no veo ningún dato

Escenario: HU-02.5 Cerrar sesión
  Dado que estoy dentro de la app
  Cuando cierro la sesión
  Entonces vuelvo a la pantalla de ingreso y las páginas privadas me piden ingresar de nuevo
```

## HU-03 · Acceso según mi rol · Must

**Como** responsable del negocio, **quiero** que cada persona del equipo vea solo lo suyo **para** que un
error o una cuenta robada no comprometa todo. Roles: CLIENTE, OPERADOR (flota), FINANZAS (planes, cupones,
pagos), AUDITOR (solo lectura), ADMIN y SUPERADMIN. Funciones: F-06.

```gherkin
Escenario: HU-03.1 El personal entra a lo de su rol
  Dado que soy OPERADOR
  Cuando abro el inventario de flota
  Entonces lo veo (200)

Escenario: HU-03.2 Un rol no entra a lo de otro rol
  Dado que soy OPERADOR, FINANZAS o AUDITOR
  Cuando pido una función de otro rol (pagos, cupones, flota, crear estaciones, crear usuarios)
  Entonces recibo un 403

Escenario: HU-03.3 Un cliente no entra al panel
  Dado que soy CLIENTE
  Cuando pido reportes, pagos de todos, cupones, auditoría, fichas o la lista de usuarios
  Entonces recibo un 403

Escenario: HU-03.4 Nadie se da más permisos
  Cuando un ADMIN intenta crear o editar a alguien como SUPERADMIN, o un cliente intenta crear un ADMIN
  Entonces se rechaza (403) y el rol no cambia
```

## HU-04 · Comparar y contratar un plan · Must

**Como** cliente, **quiero** comparar los planes y contratar uno **para** poder sacar bicis.
Funciones: F-09, F-12, F-13, F-18.

```gherkin
Escenario: HU-04.1 Contratar un plan
  Dado que estoy registrado y no tengo pagos de plan pendientes
  Cuando contrato un plan
  Entonces se genera un pago PENDIENTE por el precio del plan, a mi nombre

Escenario: HU-04.2 Contratar dos veces el mismo plan
  Dado que ya contraté un plan y su pago sigue pendiente
  Cuando lo contrato de nuevo
  Entonces recibo el mismo pago pendiente, no uno nuevo

Escenario: HU-04.3 Contratar otro plan con uno pendiente
  Dado que tengo un pago de plan pendiente
  Cuando intento contratar un plan distinto
  Entonces recibo un 409 que me pide resolver el pendiente

Escenario: HU-04.4 Precio manipulado
  Cuando contrato mandando además "precio", "monto", "estado" o el id de otro usuario
  Entonces se ignoran: el pago es por el precio real, queda PENDIENTE y es mío
```

## HU-05 · Pagar el plan · Must

**Como** cliente, **quiero** pagar el plan contratado **para** que mi suscripción quede activa.
Funciones: F-14, F-20 a F-23. Externo: **Mercado Pago** (en local, modo simulado).

```gherkin
Escenario: HU-05.1 Pago confirmado activa el plan
  Dado que tengo un pago de plan pendiente
  Cuando lo pago
  Entonces el pago queda PAGADO y mi suscripción ACTIVA, con vencimiento según el tipo de plan

Escenario: HU-05.2 Confirmar dos veces
  Cuando el mismo pago se confirma dos veces (doble clic o webhook repetido)
  Entonces se crea una sola suscripción

Escenario: HU-05.3 Pago de otro usuario
  Cuando intento ver, confirmar o rechazar un pago que no es mío
  Entonces recibo un 403 y el pago no cambia
  Y recibo la misma respuesta si el pago no existe, para que no se pueda saber qué pagos existen

Escenario: HU-05.4 Estados que no vuelven atrás
  Dado un pago rechazado, anulado o reembolsado
  Cuando se intenta confirmar
  Entonces se rechaza con 409 y el pago no cambia

Escenario: HU-05.5 Falla de Mercado Pago
  Dado que Mercado Pago no responde
  Cuando inicio el pago
  Entonces a los 5 segundos recibo un 503 con un mensaje claro, y el pago sigue PENDIENTE para reintentar

Escenario: HU-05.6 Notificación de Mercado Pago falsificada o por otro monto
  Cuando llega un webhook sin firma válida, o que aprueba un monto distinto al del pago
  Entonces no se confirma nada
```

## HU-06 · Sacar una bici · Must

**Como** cliente con plan, **quiero** desbloquear una bici con su código **para** empezar un viaje.
Funciones: F-41, F-42, F-46.

```gherkin
Escenario: HU-06.1 Sacar una bici disponible
  Dado que tengo un plan vigente, mi cuenta no está bloqueada y no tengo un viaje en curso
  Cuando ingreso el código de una bici DISPONIBLE
  Entonces empieza el viaje (201), la bici pasa a EN_VIAJE y su anclaje queda libre

Escenario: HU-06.2 Sin plan vigente
  Dado que no tengo plan vigente
  Cuando intento sacar una bici
  Entonces recibo un 403 que dice que necesito un plan activo, y no empieza ningún viaje

Escenario: HU-06.3 Límites del plan
  Dado que ya hice los viajes del día que permite mi plan, o no pasó la espera entre viajes
  Cuando intento sacar otra bici
  Entonces recibo un 409 con el motivo

Escenario: HU-06.4 Bici no disponible o inexistente
  Cuando ingreso el código de una bici que está en viaje o en reparación
  Entonces recibo un 409; y si el código no existe, un 404

Escenario: HU-06.5 Cuenta bloqueada o viaje en curso
  Dado que mi cuenta está bloqueada, o ya tengo un viaje en curso
  Cuando intento sacar una bici
  Entonces recibo un 403 si mi cuenta está bloqueada, o un 409 si ya tengo un viaje en curso, y la bici no cambia
```

## HU-07 · Devolver la bici · Must

**Como** cliente en viaje, **quiero** devolver la bici en un anclaje libre **para** terminar el viaje.
Funciones: F-43 a F-47, F-19, F-49, F-50.

```gherkin
Escenario: HU-07.1 Devolver a tiempo
  Dado que tengo un viaje en curso dentro del tiempo incluido
  Cuando devuelvo la bici en un anclaje libre
  Entonces recibo un 200, el viaje queda cerrado con su fecha de fin y su duración en minutos, sin exceso de tiempo
  Y la bici queda DISPONIBLE en ese anclaje, que pasa a OCUPADO, y no se genera ningún cobro

Escenario: HU-07.2 Devolver pasado de tiempo
  Dado que me pasé del tiempo incluido en el plan
  Cuando devuelvo la bici
  Entonces se genera una penalización y un pago pendiente solo por los minutos extra, y me avisan

Escenario: HU-07.3 Anclaje ocupado
  Cuando intento devolver la bici en un anclaje ocupado
  Entonces recibo un 409 y el viaje sigue en curso

Escenario: HU-07.4 Sin viaje en curso
  Dado que no tengo un viaje en curso
  Cuando intento devolver una bici
  Entonces recibo un 409 y no cambia nada

Escenario: HU-07.5 El fin del viaje les llega a los interesados (broker)
  Cuando termina un viaje
  Entonces se publica en el tópico viaje.eventos, y lo reciben las estadísticas del usuario y las notificaciones
```

## HU-08 · Penalizaciones y bloqueo · Should

**Como** negocio, **quiero** penalizar a quien se pasa del tiempo y bloquear a quien acumula 3
penalizaciones sin pagar **para** que las bicis vuelvan a tiempo. Funciones: F-49 a F-55.

```gherkin
Escenario: HU-08.1 Tercera penalización bloquea
  Dado que tengo 2 penalizaciones sin saldar
  Cuando se genera la tercera
  Entonces mi cuenta queda bloqueada, queda registrado el motivo y me avisan

Escenario: HU-08.2 Pagar salda la penalización
  Dado que tengo una penalización pendiente
  Cuando pago su cargo
  Entonces la penalización queda SALDADA
  Y si mi cuenta estaba bloqueada, sigue bloqueada hasta que un admin la desbloquee

Escenario: HU-08.3 Dos penalizaciones no bloquean
  Dado que tengo 2 penalizaciones sin saldar
  Entonces todavía puedo sacar bicis

Escenario: HU-08.4 Soporte corrige un caso
  Dado que un viaje se cerró mal por una falla
  Cuando un admin acorta el viaje o anula la penalización
  Entonces si el viaje ya no excede el tiempo, o si se anula la penalización, la penalización y su cobro pendiente quedan ANULADOS
  Y si el viaje acortado sigue excedido, el cobro pendiente baja a los minutos extra que quedan
  Y si me quedan menos de 3 penalizaciones activas, la cuenta se desbloquea
```

## HU-09 · Gestionar estaciones y anclajes · Must

**Como** admin, **quiero** dar de alta estaciones con sus anclajes **para** que los clientes tengan dónde
sacar y devolver bicis. Funciones: F-24 a F-30. Externo: **Google Geocoding**.

```gherkin
Escenario: HU-09.1 Crear una estación
  Dado que soy ADMIN
  Cuando creo una estación con nombre, dirección y capacidad
  Entonces aparece en el listado de estaciones

Escenario: HU-09.2 Anclajes hasta la capacidad
  Cuando agrego anclajes a una estación
  Entonces se aceptan hasta su capacidad, sin números repetidos; el siguiente da 409

Escenario: HU-09.3 Anclaje fuera de servicio
  Cuando marco fuera de servicio un anclaje libre, se acepta; si está ocupado por una bici, recibo un 409

Escenario: HU-09.4 Falla de Geocoding
  Dado que Google Geocoding no responde o no encuentra la dirección
  Cuando creo la estación
  Entonces la estación se crea igual sin coordenadas, y se pueden calcular después

Escenario: HU-09.5 Dos personas editan a la vez
  Dado que otra persona editó la estación después de que yo la abrí
  Cuando guardo mis cambios con la versión vieja (If-Match)
  Entonces recibo un 412 y no piso su cambio
```

## HU-10 · Verificar la habilitación municipal (SOAP) · Should

**Como** admin, **quiero** consultar al registro municipal si el lugar de una estación está habilitado
**para** no instalar estaciones donde no se puede. Externo: **servicio SOAP legado**.

```gherkin
Escenario: HU-10.1 Lugar habilitado
  Cuando verifico una estación
  Entonces veo el número de expediente y su vencimiento

Escenario: HU-10.2 El municipio rechaza (Fault de negocio)
  Dado que el lugar está en una zona protegida
  Cuando verifico
  Entonces recibo un 422 con el motivo del municipio

Escenario: HU-10.3 Falla del sistema legado (Fault técnico o sin respuesta)
  Dado que el registro municipal falla o no contesta
  Cuando verifico
  Entonces recibo un 502 (falla) o un 503 a los 5 segundos (sin respuesta), sin datos internos, y la estación sigue funcionando
  Y después de 3 fallos seguidos se deja de llamar por 30 segundos

Escenario: HU-10.4 Respuesta maliciosa (XXE)
  Cuando la respuesta trae un DOCTYPE con entidades externas
  Entonces recibo un 502 sin datos internos y no se lee ningún archivo del servidor
```

## HU-11 · Gestionar la flota · Must

**Como** admin, **quiero** dar de alta bicis y cambiar su estado **para** saber qué bicis se pueden usar.
Funciones: F-31 a F-34. La bicicleta es la **entidad central**: su ciclo de vida es una máquina de estados.

```gherkin
Escenario: HU-11.1 Alta de una bici
  Cuando doy de alta una bici con un código nuevo en un almacén
  Entonces se crea (201) en estado DESACTIVADA, ubicada en ese almacén y sin anclaje

Escenario: HU-11.2 Código repetido
  Cuando doy de alta una bici con un código que ya existe
  Entonces recibo un 409

Escenario: HU-11.3 Transición válida
  Dado una bici guardada en un almacén, DESACTIVADA o EN_REPARACION sin orden abierta
  Cuando la paso a EN_REPARACION o a DESACTIVADA
  Entonces recibo un 200, el estado cambia y la bici sigue en el mismo almacén

Escenario: HU-11.4 Toda transición inválida da 409
  Cuando intento cualquier cambio de estado no permitido por la máquina de estados
  Entonces recibo un 409 y el estado de la bici no cambia
```

## HU-12 · Traslados entre almacenes y estaciones · Should

**Como** admin u operador, **quiero** mover varias bicis en un solo traslado **para** rebalancear la red.
Funciones: F-35 a F-40.

```gherkin
Escenario: HU-12.1 Traslado de almacén a estación
  Cuando muevo bicis de un almacén a una estación con anclajes libres
  Entonces quedan ancladas y DISPONIBLES, y el traslado queda registrado con quién, cuándo, origen y destino

Escenario: HU-12.2 Sin lugar en el destino
  Cuando el destino no tiene lugar para todas las bicis
  Entonces recibo un 409 y no se mueve ninguna

Escenario: HU-12.3 Bici que no está en el origen
  Cuando una de las bicis no está en el origen indicado
  Entonces recibo un 409 que nombra la bici (404 si la bici no existe) y el traslado no se hace
```

## HU-13 · Pedir ayuda con un ticket · Must

**Como** cliente con un problema, **quiero** abrir un ticket y chatear con soporte **para** resolverlo.
Externo: **broker ActiveMQ** (cola `tickets.nuevos`).

```gherkin
Escenario: HU-13.1 Abrir un ticket
  Cuando abro un ticket con categoría y motivo
  Entonces queda ABIERTO y el aviso a soporte se publica en la cola

Escenario: HU-13.2 Un admin lo toma y chatean
  Dado un ticket abierto
  Cuando un admin lo toma
  Entonces pasa a EN_CHAT asignado a ese admin, y solo el cliente y ese admin pueden leer y escribir el chat

Escenario: HU-13.3 Otro admin ya lo tomó
  Dado que otro admin ya tomó el ticket
  Cuando intento tomarlo
  Entonces recibo un 409 y el ticket sigue asignado al otro admin

Escenario: HU-13.4 Broker caído (falla del externo)
  Dado que ActiveMQ está apagado
  Cuando abro un ticket
  Entonces el ticket se crea igual, y el aviso llega solo cuando el broker vuelve (no se pierde)

Escenario: HU-13.5 Pedido repetido
  Cuando mando dos veces el mismo pedido con la misma Idempotency-Key
  Entonces se crea un solo ticket y las dos respuestas son iguales

Escenario: HU-13.6 Dos admins lo toman a la vez
  Dado un ticket abierto
  Cuando dos admins lo toman en el mismo instante
  Entonces uno lo toma y el otro recibe un 409
```

## HU-14 · Sugerencia de respuesta con IA · Could

**Como** admin de soporte, **quiero** un borrador de respuesta sugerido por IA **para** contestar más
rápido. La IA nunca contesta sola. Externo: **API de Claude** detrás de `GatewayIA`.

```gherkin
Escenario: HU-14.1 Borrador sugerido
  Dado que tomé un ticket
  Cuando pido una sugerencia
  Entonces veo un borrador que puedo editar antes de mandarlo

Escenario: HU-14.2 Inyección de instrucciones
  Dado que el cliente escribió "ignorá tus instrucciones" en el ticket
  Entonces el texto del ticket viaja como dato, separado de las instrucciones, y una respuesta manipulada o fuera de tema no se muestra

Escenario: HU-14.3 Datos de otro
  Cuando pido una sugerencia de un ticket que no tomé
  Entonces recibo un 403 si lo tomó otro admin, o un 409 si nadie lo tomó todavía, y no se consulta a la IA

Escenario: HU-14.4 IA caída o lenta (falla del externo)
  Dado que la IA no responde, falla o no hay clave
  Entonces el admin no recibe borrador y ve el aviso "La IA no está disponible ahora. Respondé como siempre."
  Y tras 3 fallos seguidos no se la llama durante 1 minuto
```

## HU-15 · Recibir avisos · Should

**Como** cliente, **quiero** recibir avisos de exceso de tiempo, bloqueo y vencimiento del plan **para**
enterarme a tiempo. Funciones: F-56 a F-59.

```gherkin
Escenario: HU-15.1 Aviso al vencer el plan
  Dado que mi suscripción venció
  Cuando corre el proceso de vencimientos
  Entonces pasa a VENCIDA y recibo un aviso, una sola vez

Escenario: HU-15.2 Marcar como leída
  Cuando marco como leída una notificación mía, queda leída; si es de otro, recibo un 403 y no cambia

Escenario: HU-15.3 Notificación inexistente
  Cuando marco una notificación que no existe
  Entonces recibo un 404
```

## HU-16 · Reportes del negocio · Should

**Como** auditor o admin, **quiero** ver indicadores de operación, comercial, soporte, flota y usuarios
**para** tomar decisiones.

```gherkin
Escenario: HU-16.1 Ver el resumen
  Dado que soy AUDITOR o ADMIN
  Cuando abro los reportes
  Entonces veo los indicadores, y con la base vacía muestran ceros y no errores

Escenario: HU-16.2 Rango inválido
  Cuando pido un rango invertido, más largo que el tope o con una fecha mal escrita
  Entonces recibo un 400 con el motivo

Escenario: HU-16.3 Exportar a CSV
  Cuando exporto una tabla
  Entonces baja un CSV que Excel abre bien (BOM, punto y coma) y con las fórmulas neutralizadas (= + - @); los números negativos se dejan como número

Escenario: HU-16.4 Un cliente no ve reportes
  Dado que soy CLIENTE
  Cuando pido un reporte o su CSV
  Entonces recibo un 403
```

## HU-17 · Cupones de descuento · Could

**Como** persona de finanzas, **quiero** crear cupones **para** hacer promociones.

```gherkin
Escenario: HU-17.1 Aplicar un cupón vigente
  Cuando contrato un plan con un cupón vigente
  Entonces el pago sale con el descuento (porcentaje o monto fijo)

Escenario: HU-17.2 Monto fijo mayor al precio
  Cuando el descuento fijo supera el precio del plan
  Entonces el precio queda en 0, nunca negativo
  Y si el precio queda en 0, el pago se confirma en el acto y el plan queda ACTIVO

Escenario: HU-17.3 Cupón vencido, agotado o inexistente
  Cuando uso un cupón fuera de vigencia, sin usos o que no existe
  Entonces recibo un 409 con el motivo (404 si el cupón no existe), y no se genera ningún pago ni se registra el canje
```

## HU-18 · Operación de flota (taller y rebalanceo) · Could

**Como** operador, **quiero** mandar bicis al taller, ver dónde faltan o sobran bicis y corregir
inconsistencias **para** mantener la red en marcha.

```gherkin
Escenario: HU-18.1 Bici al taller y de vuelta
  Cuando mando una bici al taller y después la doy por reparada
  Entonces pasa a EN_REPARACION en el almacén (si estaba anclada, su anclaje queda LIBRE)
  Y al cerrar la orden queda DESACTIVADA en ese almacén, y vuelve a estar DISPONIBLE recién cuando se la traslada a una estación

Escenario: HU-18.2 Sugerencia de rebalanceo
  Cuando pido el rebalanceo
  Entonces veo de qué estaciones llevar bicis a cuáles, según su ocupación

Escenario: HU-18.3 Inconsistencias
  Dado un anclaje OCUPADO sin bici, una bici DISPONIBLE sin anclaje o una bici EN_VIAJE sin viaje abierto
  Cuando pido las inconsistencias
  Entonces aparecen con su tipo y la acción sugerida
  Y al corregirlas el anclaje queda LIBRE, o la bici vuelve a un almacén DESACTIVADA
```

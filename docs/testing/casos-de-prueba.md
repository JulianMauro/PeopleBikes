# Casos de prueba (punto 43)

PeopleBikes · Grupo 3 · Entrega final 07/12/2026

Un caso por criterio de las [historias de usuario](historias-de-usuario.md) (76) y 28 casos de más,
negativos o de borde. Cada caso de más va después del criterio al que pertenece. El test de cada caso
está en su línea **Automatizado** y en la [matriz de trazabilidad](matriz-trazabilidad.md); el resultado
es el de las corridas finales del [informe de ejecución](informe-ejecucion.md).

La prioridad sale del MoSCoW de cada historia: Must = Alta (HU-01 a HU-07, HU-09, HU-11, HU-13), Should =
Media (HU-08, HU-10, HU-12, HU-15, HU-16), Could = Baja (HU-14, HU-17, HU-18).

**Conteo**

| | Casos | % |
|---|---|---|
| Positivos | 27 | 26,0 % |
| Negativos | 58 | 55,8 % |
| Borde | 19 | 18,3 % |
| **Negativos + borde** | **77** | **74,0 %** |
| **Total** | **104** | 100 % |

**Resultado:** pasan los 104. CP-103 (D-27) y CP-104 (D-28) fallaban por defectos de la Parte A; se
arreglaron en esta entrega y ahora tienen un test del backend. CP-083 fallaba por D-30 (lo encontró
SonarQube) cuando el proceso corre solo cada hora; se arregló y ahora tiene ese test.

Los 104 casos tienen al menos un test automatizado. Estos lo hacen solo en parte o de costado:

- Cubren en parte: CP-003 (ningún test mira que el `detail` nombre el campo), CP-012, CP-030, CP-045,
  CP-046, CP-068 y CP-079.
- El test mira el mensaje y no el código HTTP en uno de los casos: CP-036 (bici no disponible) y CP-037
  (cuenta bloqueada).
- Cobertura indirecta: CP-009 (solo el script de seguridad, sin test de backend), CP-053 (geocoding
  mockeado) y CP-085 (es una parte de otro test).

El detalle está en cada caso.

---

## HU-01 · Registrarme

### CP-001 · Registro con datos válidos
- **Criterio:** HU-01.1 · **Tipo:** positivo · **Prioridad:** Alta
- **Precondición:** no hay ninguna cuenta con ese email.
- **Datos:** nombre "Ana", apellido "Pérez", un email único, password `password123`.
- **Pasos:** 1. Abrir `/login` y tocar "Registrate". 2. Completar el formulario. 3. Tocar "Registrarme".
- **Resultado esperado:** `POST /api/auth/register` responde 201 con access token, refresh token y el usuario con rol CLIENTE. La app queda en el inicio ("Desbloquear bici") con el nombre en el menú.
- **Automatizado:** sí · `e2e/tests/01-registro-ingreso.spec.ts` («una persona nueva se registra, cierra sesión y vuelve a ingresar a su inicio»); `UsuarioServiceTest#elRegistroPublicoSiempreCreaUnCliente`; Postman «Registro (HU-01.1)»

### CP-002 · Registro con un email que ya existe
- **Criterio:** HU-01.2 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** existe una cuenta `ana@ejemplo.com`.
- **Datos:** email ` ANA@ejemplo.com` (otras mayúsculas y un espacio adelante).
- **Pasos:** 1. Registrarse con ese email. 2. Buscar las cuentas con ese email.
- **Resultado esperado:** 409 Problem Details "ya existe un usuario con ese email". Sigue habiendo una sola cuenta.
- **Automatizado:** sí · `UsuarioServiceTest#unEmailRepetidoDa409AunqueVengaConOtrasMayusculas` (entra por el alta del panel, que usa el mismo método interno); Postman «Registro con email repetido (HU-01.2)» (por `POST /api/auth/register`)

### CP-003 · Registro con datos inválidos
- **Criterio:** HU-01.3 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** ninguna.
- **Datos:** a) sin email; b) email `ana@`; c) password de 7 caracteres.
- **Pasos:** 1. Registrarse con cada juego de datos.
- **Resultado esperado:** 400 `application/problem+json` con `type`, `title`, `status` y un `detail` que nombra el campo ("el email es obligatorio", "el email no tiene un formato valido", "la password debe tener entre 8 y 72 caracteres"). Sin stack trace. No se crea la cuenta.
- **Automatizado:** en parte · SEC-06 («Validación fallida (registro sin email)») cubre a); Postman «Registro con datos inválidos (HU-01.3)» (b y c: 400 en Problem Details)
- **Defecto:** D-02, D-18

### CP-004 · Un pedido mal armado da 400, no 500
- **Criterio:** HU-01.3 (transversal: Problem Details) · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** ninguna.
- **Datos:** un multipart con el boundary roto a `/api/migraciones`; `GET /api/tickets?=`; un archivo más grande que el máximo.
- **Pasos:** 1. Mandar el multipart roto. 2. Mandar el GET con `?=`. 3. Subir el archivo grande.
- **Resultado esperado:** 1 y 2 dan 400 Problem Details "el pedido esta mal armado y no se pudo leer". 3 sigue dando 413. Nunca 500.
- **Automatizado:** sí · `PedidoMalArmadoTest#unMultipartRotoDa400`; `PedidoMalArmadoTest#unParametroInvalidoEnLaUrlDa400`; `PedidoMalArmadoTest#unArchivoDemasiadoGrandeSigueDando413`
- **Defecto:** D-25

### CP-005 · El registro ignora rol, activo e id
- **Criterio:** HU-01.4 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** ninguna.
- **Datos:** cuerpo válido más `"rol":"SUPERADMIN"` (o `"ADMIN"`), `"activo":false`, `"id":1`.
- **Pasos:** 1. Registrarse con ese cuerpo. 2. Leer el usuario creado.
- **Resultado esperado:** 201. La cuenta queda CLIENTE, activa y con un id nuevo.
- **Automatizado:** sí · SEC-12 («Registro mandando rol SUPERADMIN, activo=false e id=1»); `AltaDeAdminsTest#elRegistroPublicoIgnoraElRolAdmin`; SEC-03; Postman «Registro mandando rol ADMIN (HU-01.4)»

## HU-02 · Iniciar y cerrar sesión

### CP-006 · Ingreso correcto
- **Criterio:** HU-02.1 · **Tipo:** positivo · **Prioridad:** Alta
- **Precondición:** una cuenta activa.
- **Datos:** el email y la password de esa cuenta.
- **Pasos:** 1. Ingresar desde `/login`.
- **Resultado esperado:** `POST /api/auth/login` responde 200 con `accessToken` y `refreshToken`, y la app entra al inicio.
- **Automatizado:** sí · `e2e/tests/01-registro-ingreso.spec.ts` («una persona nueva se registra, cierra sesión y vuelve a ingresar a su inicio»); k6 (`login 200`, 50 usuarios durante 5 min); SEC-01; `AuthServiceTest#loginConCredencialesValidasDevuelveUnAccessYUnRefreshDelUsuario`; Postman «Login (HU-02.1)»

### CP-007 · Contraseña incorrecta
- **Criterio:** HU-02.2 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** una cuenta activa.
- **Datos:** a) el email correcto con otra password; b) un email que no existe.
- **Pasos:** 1. Ingresar con a). 2. Ingresar con b), desde otra IP.
- **Resultado esperado:** los dos dan 401 con el mismo mensaje, "credenciales invalidas".
- **Automatizado:** sí · `HashesHeredadosTest#unUsuarioConOtraFuncionEntraYQuedaEnBcrypt` (a); `SeguridadEndurecimientoTest#bloqueaElLoginTrasCincoIntentosFallidos` (b). Ningún test compara los mensajes.; `AuthServiceTest#unLoginFallidoDaSiempreElMismo401SinDecirPorQue`; Postman «Login con contraseña incorrecta (HU-02.2)»

### CP-008 · Fuerza bruta: el sexto intento desde la misma IP
- **Criterio:** HU-02.3 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** el contador de esa IP está vacío.
- **Datos:** IP 203.0.113.10; email inexistente y password cualquiera.
- **Pasos:** 1. Fallar 5 logins desde esa IP. 2. Intentar el sexto. 3. Intentar desde 203.0.113.99.
- **Resultado esperado:** los primeros 5 dan 401. El sexto da 429 con el header `Retry-After`. Desde la otra IP da 401, no 429.
- **Automatizado:** sí · `SeguridadEndurecimientoTest#bloqueaElLoginTrasCincoIntentosFallidos`; `SeguridadEndurecimientoTest#otraIpNoQuedaAfectadaPorElBloqueoAjeno`; SEC-02

### CP-009 · Fuerza bruta: no se esquiva mandando otra IP en X-Forwarded-For
- **Criterio:** HU-02.3 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** una IP ya bloqueada por 5 fallos; la app atrás de nginx.
- **Datos:** header `X-Forwarded-For` con otra IP.
- **Pasos:** 1. Pedir el login a través de nginx con el header cambiado.
- **Resultado esperado:** nginx pisa el header y el backend ve la IP real. No se gana un intento nuevo por cambiar el header.
- **Automatizado:** sí, solo en el script de seguridad · SEC-02 («Por nginx, mandar X-Forwarded-For con otra IP no cambia la IP que ve el backend»). No hay test de backend: el puerto 8080 directo sí confía en el header, pero solo escucha en 127.0.0.1.

### CP-010 · Token vencido, alterado, alg "none" o de otro emisor
- **Criterio:** HU-02.4 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** un cliente con un token válido.
- **Datos:** a) un token vencido; b) la firma alterada; c) `alg: none`; d) `iss` distinto de `peoplebikes`; e) firmado con otra clave.
- **Pasos:** 1. Llamar a `GET /api/viajes` con cada token.
- **Resultado esperado:** 401 Problem Details en todos los casos, sin datos. Como control, el token legítimo da 200.
- **Automatizado:** sí · `ProblemDetailsTest#unTokenVencidoDa401`; `ProblemDetailsTest#unTokenDeOtroEmisorDa401AunqueLaFirmaSeaCorrecta`; SEC-01 (b, c, e); `AuthServiceTest#unRefreshInvalidoDa401SinTocarLaBase`; Postman «Mis datos sin token (HU-02.4)»

### CP-011 · Refresh token usado como access token
- **Criterio:** HU-02.4 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** un cliente recién registrado.
- **Datos:** el `refreshToken` del registro.
- **Pasos:** 1. Llamar a `GET /api/viajes` con el refresh token en `Authorization`.
- **Resultado esperado:** 401.
- **Automatizado:** sí · SEC-01 («Refresh token usado como access token»)

### CP-012 · Cerrar sesión
- **Criterio:** HU-02.5 · **Tipo:** positivo · **Prioridad:** Alta
- **Precondición:** sesión iniciada.
- **Datos:** —
- **Pasos:** 1. Tocar "Salir". 2. Abrir una página privada (por ejemplo `/cuenta`).
- **Resultado esperado:** vuelve a `/login`, el token se borra del navegador y la página privada manda al login. El JWT no se revoca en el servidor: sirve hasta que vence.
- **Automatizado:** en parte · `e2e/tests/01-registro-ingreso.spec.ts` («una persona nueva se registra, cierra sesión y vuelve a ingresar a su inicio»); el paso 2 no está automatizado

## HU-03 · Acceso según mi rol

### CP-013 · Un OPERADOR entra al inventario de flota
- **Criterio:** HU-03.1 · **Tipo:** positivo · **Prioridad:** Alta
- **Precondición:** una cuenta OPERADOR creada por un ADMIN.
- **Datos:** el token del OPERADOR.
- **Pasos:** 1. `GET /api/admin/flota/inventario`.
- **Resultado esperado:** 200.
- **Automatizado:** sí · SEC-11 («Control: el OPERADOR ve el inventario de flota»)

### CP-014 · El personal no entra a las funciones de otro rol
- **Criterio:** HU-03.2 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** cuentas OPERADOR, FINANZAS y AUDITOR.
- **Datos:** OPERADOR → `/api/admin/pagos`, `/api/admin/cupones`, `/api/usuarios`; FINANZAS → `/api/admin/flota/inventario`, `POST /api/usuarios`; AUDITOR → `/api/admin/pagos`, `POST /api/admin/cupones`, `POST /api/estaciones`, acciones directas.
- **Pasos:** 1. Hacer cada pedido con el token del rol.
- **Resultado esperado:** 403 en todos.
- **Automatizado:** sí · SEC-11; `AdminSeguridadTest#unAuditorConsultaPeroNoPuedeHacerAcciones`

### CP-015 · Un cliente no entra al panel
- **Criterio:** HU-03.3 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** una cuenta CLIENTE.
- **Datos:** `/api/reportes/resumen`, `/api/admin/pagos`, `/api/admin/cupones`, `/api/admin/auditoria`, `/api/admin/fichas/usuarios/{id}`, `/api/usuarios`.
- **Pasos:** 1. Hacer cada pedido con el token del cliente.
- **Resultado esperado:** 403 Problem Details en todos.
- **Automatizado:** sí · SEC-11; `AdminSeguridadTest#unClienteRecibe403EnLasConsultasYEnLasAcciones`; `ReporteControllerTest#unClienteRecibe403`; Postman «Un cliente no lista usuarios (HU-03.3)»

### CP-016 · Nadie se da más permisos
- **Criterio:** HU-03.4 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** un ADMIN, un SUPERADMIN y un CLIENTE.
- **Datos:** a) ADMIN o SUPERADMIN crean un usuario con rol SUPERADMIN; b) ADMIN se edita a sí mismo a SUPERADMIN; c) CLIENTE crea un ADMIN.
- **Pasos:** 1. Hacer cada pedido. 2. Releer el rol.
- **Resultado esperado:** 403 en los tres y el rol no cambia.
- **Automatizado:** sí · `RolSuperadminTest#niUnAdminNiUnSuperadminCreanSuperadmins`; `RolSuperadminTest#unAdminNoSePuedeAsignarSuperadminEditando`; `AltaDeAdminsTest#unClienteNoPuedeCrearUsuarios`

### CP-017 · Un cliente no pasa a personal porque le cambien el rol
- **Criterio:** HU-03.4 · **Tipo:** borde · **Prioridad:** Alta
- **Precondición:** un CLIENTE registrado con una password de 8 caracteres.
- **Datos:** `PUT /api/usuarios/{id}` con rol OPERADOR, FINANZAS, AUDITOR o ADMIN.
- **Pasos:** 1. Un ADMIN edita al cliente con cada rol.
- **Resultado esperado:** 409 ("crea la cuenta del personal con una password fuerte"). El rol sigue siendo CLIENTE.
- **Automatizado:** sí · `UsuarioServiceTest#unClienteNoPasaAlPanelCambiandoleElRol`
- **Defecto:** D-21

### CP-018 · Password del personal: 11 caracteres no alcanzan, 12 con letras y números sí
- **Criterio:** HU-03.4 · **Tipo:** borde · **Prioridad:** Alta
- **Precondición:** sesión de ADMIN.
- **Datos:** `abcdef12345` (11), `abcdefghijkl` (sin números), `123456789012` (sin letras), `abcdef123456` (12, válida).
- **Pasos:** 1. Crear un ADMIN con cada password.
- **Resultado esperado:** las tres primeras dan 400 "al menos 12 caracteres, con letras y numeros". La última da 201 y la respuesta no trae la password.
- **Automatizado:** sí · `UsuarioServiceTest#elPersonalNecesitaUnaPasswordFuerte`; `AltaDeAdminsTest#unAdminCreaOtroAdminSoloConPasswordFuerte`; SEC-03

## HU-04 · Comparar y contratar un plan

### CP-019 · Contratar un plan
- **Criterio:** HU-04.1 · **Tipo:** positivo · **Prioridad:** Alta
- **Precondición:** un cliente sin plan vigente y sin pagos de plan pendientes; un plan activo de $1500.
- **Datos:** el id del plan.
- **Pasos:** 1. En "Planes", tocar "Contratar <plan>".
- **Resultado esperado:** `POST /api/suscripciones` responde 201 con un pago PENDIENTE de $1500, concepto MEMBRESIA, a nombre del cliente. El botón pasa a "Pagar".
- **Automatizado:** sí · `SuscripcionUsuarioServiceTest#contratarSinNadaPendienteGeneraElPago`; `e2e/tests/02-contratar-plan.spec.ts` («un cliente contrata un plan, lo paga y queda con la suscripción activa»); Postman «Contratar el plan (HU-04.1)»

### CP-020 · No se contrata con un plan vigente ni un plan desactivado
- **Criterio:** HU-04.1 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** a) el cliente ya tiene un plan ACTIVO vigente; b) el plan está desactivado.
- **Datos:** el id de un plan.
- **Pasos:** 1. Contratar.
- **Resultado esperado:** a) 409 "ya tenes un plan vigente"; b) 409 "la membresia no esta activa". En los dos no se genera ningún pago.
- **Automatizado:** sí · `SuscripcionUsuarioServiceTest#conUnPlanVigenteNoSePuedeContratarOtro`; `SuscripcionUsuarioServiceTest#unPlanDesactivadoNoSePuedeContratar`

### CP-021 · Contratar dos veces el mismo plan
- **Criterio:** HU-04.2 · **Tipo:** borde · **Prioridad:** Alta
- **Precondición:** el cliente tiene un pago PENDIENTE por el plan X.
- **Datos:** el id del plan X.
- **Pasos:** 1. Contratar X de nuevo (doble clic o reintento).
- **Resultado esperado:** devuelve el mismo pago (mismo id). No se crea otro.
- **Automatizado:** sí · `SuscripcionUsuarioServiceTest#contratarDeNuevoElMismoPlanDevuelveElPagoPendiente`

### CP-022 · Contratar otro plan con uno pendiente
- **Criterio:** HU-04.3 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** el cliente tiene un pago PENDIENTE por el plan X.
- **Datos:** el id del plan Y.
- **Pasos:** 1. Contratar Y.
- **Resultado esperado:** 409 "ya tenes un pago pendiente por el plan X: pagalo o rechazalo…". No se crea otro pago.
- **Automatizado:** sí · `SuscripcionUsuarioServiceTest#conUnPagoDePlanPendienteNoSePuedeContratarOtroPlan`

### CP-023 · Precio manipulado al contratar
- **Criterio:** HU-04.4 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** un plan de $5000.
- **Datos:** cuerpo con `membresiaId` más `precio: 1`, `monto: 1`, `estado: "PAGADO"` y el `usuarioId` de otro.
- **Pasos:** 1. `POST /api/suscripciones` con ese cuerpo.
- **Resultado esperado:** 201. Monto $5000, PENDIENTE y a nombre de quien llamó.
- **Automatizado:** sí · SEC-12 («Contratar mandando precio, monto, estado y usuarioId de más»)

## HU-05 · Pagar el plan

### CP-024 · El pago confirmado activa el plan
- **Criterio:** HU-05.1 · **Tipo:** positivo · **Prioridad:** Alta
- **Precondición:** un pago de plan PENDIENTE; pasarela en modo simulado.
- **Datos:** un plan SEMANAL (7 días).
- **Pasos:** 1. En "Mi cuenta → Pagos", tocar "Pagar".
- **Resultado esperado:** el pago queda PAGADO con referencia `SIM-…`. Se crea una suscripción ACTIVA que vence a los 7 días (INDIVIDUAL 1, MENSUAL 30). Si había otro plan vigente, la nueva arranca cuando ese termina.
- **Automatizado:** sí · `e2e/tests/02-contratar-plan.spec.ts` («un cliente contrata un plan, lo paga y queda con la suscripción activa»); `PagoServiceTest#unPlanPagadoConOtroVigenteArrancaCuandoTerminaElVigente`; `MercadoPagoServiceTest#unPagoAprobadoPorElMontoCorrectoSeConfirma`; Postman «Confirmar el pago (HU-05.1)»

### CP-025 · Confirmar dos veces el mismo pago
- **Criterio:** HU-05.2 · **Tipo:** borde · **Prioridad:** Alta
- **Precondición:** un pago de plan PENDIENTE.
- **Datos:** la misma referencia `MP-1` dos veces.
- **Pasos:** 1. Confirmar. 2. Confirmar de nuevo (webhook repetido).
- **Resultado esperado:** la segunda devuelve el estado actual sin volver a aplicar nada. Hay una sola suscripción.
- **Automatizado:** sí · `PagoServiceTest#confirmarDosVecesElMismoPagoDePlanCreaUnaSolaSuscripcion`; Postman «Confirmar el mismo pago otra vez (HU-05.2)» y «El plan se activó una sola vez (HU-05.2)»

### CP-026 · Operar sobre el pago de otro usuario
- **Criterio:** HU-05.3 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** el cliente B tiene un pago; el cliente A no es admin.
- **Datos:** el id del pago de B.
- **Pasos:** 1. A lo pide (`GET /api/pagos/{id}`). 2. A lo confirma. 3. A lo rechaza. 4. A inicia el checkout.
- **Resultado esperado:** 403 en los cuatro. El pago de B no cambia. Como control, B ve su pago con 200.
- **Automatizado:** sí · `PagoServiceTest#nadieOperaSobreElPagoDeOtroSalvoUnAdmin`; SEC-04; `MercadoPagoServiceTest#noSePagaUnPagoAjeno`

### CP-104 · Un pago inexistente responde igual que uno ajeno
- **Criterio:** HU-05.3 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** el cliente A tiene un pago; el cliente B no es admin.
- **Datos:** el id del pago de A y un id que no existe (999999999).
- **Pasos:** 1. B pide los dos (`GET /api/pagos/{id}`). 2. B confirma los dos.
- **Resultado esperado:** la misma respuesta en los dos casos, para que B no pueda saber qué pagos existen.
- **Resultado obtenido:** pasa. Antes del arreglo de D-28 daba 403 para el pago de A y 404 para el inexistente.
- **Automatizado:** sí · `PagoServiceTest#aUnClienteUnPagoInexistenteLeRespondeLoMismoQueUnoAjeno`; `PagoServiceTest#aUnAdminUnPagoInexistenteLeDa404`; script HTTP `docs/testing/evidencias/defectos/D-28-ids-de-pago-ajenos.sh`
- **Defecto:** D-28

### CP-027 · Estados que no vuelven atrás
- **Criterio:** HU-05.4 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** tres pagos: RECHAZADO, ANULADO y REEMBOLSADO.
- **Datos:** el id de cada uno.
- **Pasos:** 1. Confirmar cada uno.
- **Resultado esperado:** 409 con el motivo ("fue rechazado", "fue anulado por soporte", "fue reembolsado"). El estado no cambia.
- **Automatizado:** sí · `PagoServiceTest#unPagoRechazadoNoSePuedeConfirmar`; `PagoServiceTest#unPagoAnuladoNoSePuedeConfirmar`; `PagoServiceTest#unPagoReembolsadoNoVuelveAPagado`

### CP-028 · Un pago ya cobrado no se puede rechazar
- **Criterio:** HU-05.4 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** un pago PAGADO.
- **Datos:** el id del pago.
- **Pasos:** 1. `POST /api/pagos/{id}/rechazar`.
- **Resultado esperado:** 409 "el pago ya fue confirmado: no se puede rechazar". Sigue PAGADO.
- **Automatizado:** sí · `PagoServiceTest#unPagoYaCobradoNoSePuedeRechazar`

### CP-029 · Mercado Pago no responde
- **Criterio:** HU-05.5 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** Mercado Pago habilitado (`MP_ACCESS_TOKEN`) y su API sin responder.
- **Datos:** un pago PENDIENTE propio.
- **Pasos:** 1. `POST /api/pagos/{id}/checkout`. 2. Medir el tiempo. 3. Releer el pago.
- **Resultado esperado:** a los 5 s (timeout del cliente), 503 con un mensaje claro. El pago sigue PENDIENTE, sin preferencia asociada, y se puede reintentar.
- **Automatizado:** sí · `MercadoPagoServiceTest#siMercadoPagoNoRespondeElCheckoutDa503YElPagoSigueIntacto`; `MercadoPagoServiceTest#elTimeoutDelClienteEsDeCincoSegundos`
- **Defecto:** D-03

### CP-030 · Webhook falsificado o por otro monto
- **Criterio:** HU-05.6 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** secreto de webhook configurado; un pago PENDIENTE de $5000.
- **Datos:** a) un webhook sin `x-signature` o con una firma de otro id; b) un pago aprobado en MP por $4000.
- **Pasos:** 1. Mandar a) a `/api/pagos/webhook/mercadopago`. 2. Hacer que MP informe b).
- **Resultado esperado:** a) 401 y la bitácora registra FIRMA_INVALIDA. b) no se confirma. En los dos casos el pago sigue PENDIENTE.
- **Automatizado:** en parte · `FirmaWebhookMercadoPagoTest#siCambiaElIdLaFirmaYaNoSirve`; `FirmaWebhookMercadoPagoTest#sinHeaderNoPasa`; `MercadoPagoServiceTest#unPagoAprobadoPorOtroMontoNoSeConfirma`. El 401 del controller no tiene test.

### CP-031 · Pago aprobado con una referencia que no es nuestra
- **Criterio:** HU-05.6 · **Tipo:** borde · **Prioridad:** Alta
- **Precondición:** Mercado Pago habilitado.
- **Datos:** un pago aprobado en MP con `external_reference` desconocida.
- **Pasos:** 1. Procesar la notificación.
- **Resultado esperado:** se ignora y queda en el log. No se confirma ningún pago.
- **Automatizado:** sí · `MercadoPagoServiceTest#unaReferenciaQueNoEsNuestraSeIgnora`

## HU-06 · Sacar una bici

### CP-032 · Sacar una bici disponible
- **Criterio:** HU-06.1 · **Tipo:** positivo · **Prioridad:** Alta
- **Precondición:** plan vigente, cuenta sin bloqueo, sin viaje en curso; bici DISPONIBLE anclada.
- **Datos:** el código de la bici.
- **Pasos:** 1. En el inicio, escribir el código y tocar "Desbloquear".
- **Resultado esperado:** `POST /api/viajes/iniciar` responde 201. La bici pasa a EN_VIAJE sin anclaje, el anclaje queda LIBRE y el contador de usuarios activos sube 1.
- **Automatizado:** sí · `ViajeServiceTest#iniciarRetiraLaBiciLiberaElAnclajeYSumaUnUsuarioActivo`; `e2e/tests/03-sacar-devolver-bici.spec.ts` («un cliente con plan activo desbloquea una bici y la devuelve en otra estación»); k6 (`iniciar viaje 201`); Postman «Sacar la bici (HU-06.1)»

### CP-033 · Sacar una bici sin plan vigente
- **Criterio:** HU-06.2 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** el cliente no tiene un plan ACTIVO vigente.
- **Datos:** el código de una bici DISPONIBLE.
- **Pasos:** 1. Intentar desbloquearla.
- **Resultado esperado:** **403** "no tenes un plan activo: contrata uno…" y no se crea el viaje. El front muestra el aviso de contratar plan.
- **Automatizado:** sí · `ViajeServiceTest#sinPlanVigenteNoSeSacaUnaBici`; Postman «Sacar bici sin plan vigente (HU-06.2)» (mira el 403)

### CP-034 · Límite de viajes por día
- **Criterio:** HU-06.3 · **Tipo:** borde · **Prioridad:** Alta
- **Precondición:** un plan de 5 viajes por día.
- **Datos:** a) 4 viajes hoy; b) 5 viajes hoy.
- **Pasos:** 1. Intentar sacar otra bici en cada caso.
- **Resultado esperado:** a) se puede (201). b) 409 "ya usaste los 5 viajes de hoy que incluye tu plan".
- **Automatizado:** sí · `ViajeServiceTest#conCuatroViajesHoySePuedeSacarOtraYConCincoNo`

### CP-035 · Espera entre viajes
- **Criterio:** HU-06.3 · **Tipo:** borde · **Prioridad:** Alta
- **Precondición:** un plan con 15 min de espera.
- **Datos:** a) el último viaje terminó hace 10 min; b) hace 15 min.
- **Pasos:** 1. Intentar sacar una bici en cada caso.
- **Resultado esperado:** a) 409 "tenes que esperar 5 minuto(s) mas…". b) se puede.
- **Automatizado:** sí · `ViajeServiceTest#hayQueEsperarLoQueDiceElPlanDesdeElUltimoViaje`

### CP-036 · Bici no disponible o inexistente
- **Criterio:** HU-06.4 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** cliente habilitado para viajar.
- **Datos:** a) una bici EN_REPARACION (o EN_VIAJE); b) el código `NO-EXISTE`.
- **Pasos:** 1. Intentar desbloquear cada una.
- **Resultado esperado:** a) 409 "la bicicleta no esta disponible". b) 404 "bicicleta no encontrada". No se crea el viaje.
- **Automatizado:** sí; el 409 de la bici no disponible se mira por el mensaje · `ViajeServiceTest#unaBiciQueNoEstaDisponibleNoSePuedeSacar`; `ViajeServiceTest#unCodigoDeBiciInexistenteDa404`; Postman «Sacar una bici que no existe (HU-06.4)» (mira el 404)

### CP-037 · Cuenta bloqueada o viaje en curso
- **Criterio:** HU-06.5 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** a) la cuenta tiene un bloqueo activo; b) el cliente ya tiene un viaje en curso.
- **Datos:** el código de una bici DISPONIBLE.
- **Pasos:** 1. Intentar desbloquearla.
- **Resultado esperado:** a) **403** "la cuenta esta bloqueada"; b) 409 "ya tenes un viaje en curso". La bici sigue DISPONIBLE en su anclaje.
- **Automatizado:** sí; el 403 de la cuenta bloqueada se mira por el mensaje · `ViajeServiceTest#conLaCuentaBloqueadaNoSeSacaUnaBici`; `ViajeServiceTest#conUnViajeEnCursoNoSeSacaOtraBici`; Postman «Sacar otra con un viaje en curso (HU-06.5)» (mira el 409)

## HU-07 · Devolver la bici

### CP-038 · Devolver a tiempo
- **Criterio:** HU-07.1 · **Tipo:** positivo · **Prioridad:** Alta
- **Precondición:** un viaje en curso dentro del tiempo del plan; otra estación con un anclaje libre.
- **Datos:** la estación de destino y el número del anclaje.
- **Pasos:** 1. Elegir la estación y el anclaje. 2. Tocar "Devolver bici".
- **Resultado esperado:** `POST /api/viajes/finalizar` responde 200. El viaje queda cerrado (con `fechaFin`, su duración en minutos y `excedioTiempo` en false), la bici queda DISPONIBLE en ese anclaje, el anclaje pasa a OCUPADO, el de origen sigue LIBRE y no hay strike ni cobro.
- **Automatizado:** sí · `ViajeServiceTest#finalizarDentroDelTiempoAnclaLaBiciSinStrike`; `e2e/tests/03-sacar-devolver-bici.spec.ts` («un cliente con plan activo desbloquea una bici y la devuelve en otra estación»); k6 (`finalizar viaje 200`)

### CP-039 · Devolver pasado de tiempo
- **Criterio:** HU-07.2 · **Tipo:** borde · **Prioridad:** Alta
- **Precondición:** un plan de 30 min con tarifa extra de $X por minuto; el viaje lleva 45 min.
- **Datos:** un anclaje libre.
- **Pasos:** 1. Devolver la bici.
- **Resultado esperado:** viaje cerrado con `excedioTiempo` en true. Se crea un strike ACTIVO, un pago PENDIENTE de TIEMPO_EXTRA por 15 × $X y una notificación TIEMPO_EXTRA.
- **Automatizado:** sí · `ViajeServiceTest#finalizarFueraDeTiempoGeneraStrike`; `StrikeServiceTest#pasarseDelTiempoCobraSoloLosMinutosExtraYAvisa`

### CP-040 · Devolver en un anclaje ocupado
- **Criterio:** HU-07.3 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** viaje en curso; el anclaje elegido está OCUPADO.
- **Datos:** el id del anclaje ocupado.
- **Pasos:** 1. Devolver la bici ahí.
- **Resultado esperado:** 409 "el anclaje de destino no esta libre". El viaje sigue en curso y la bici sigue EN_VIAJE.
- **Automatizado:** sí · `ViajeServiceTest#cerrarEnAnclajeOcupadoDevuelve409`

### CP-041 · Devolver sin viaje en curso
- **Criterio:** HU-07.4 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** el cliente no tiene un viaje abierto.
- **Datos:** un anclaje libre.
- **Pasos:** 1. `POST /api/viajes/finalizar`.
- **Resultado esperado:** 409 "no tenes un viaje en curso". No cambia nada.
- **Automatizado:** sí · `ViajeServiceTest#finalizarSinViajeEnCursoDevuelve409YNoTocaNada`

### CP-042 · El fin del viaje llega a los dos suscriptores
- **Criterio:** HU-07.5 · **Tipo:** positivo · **Prioridad:** Alta
- **Precondición:** broker levantado.
- **Datos:** un viaje de 12 min.
- **Pasos:** 1. Cerrar el viaje. 2. Esperar al broker.
- **Resultado esperado:** el evento sale por el tópico `viaje.eventos`. Las estadísticas del usuario suman 12 min y se crea 1 notificación VIAJE_FINALIZADO.
- **Automatizado:** sí · `ResilienciaMensajeriaTest#unViajeFinalizadoLeLlegaALosDosSuscriptoresDelTopico`

### CP-043 · Un evento repetido se procesa una sola vez
- **Criterio:** HU-07.5 · **Tipo:** borde · **Prioridad:** Alta
- **Precondición:** broker levantado.
- **Datos:** el mismo mensaje (mismo id) publicado dos veces, más otro distinto.
- **Pasos:** 1. Publicar los mensajes en el tópico.
- **Resultado esperado:** las estadísticas cuentan 2 viajes, no 3. El repetido se descarta.
- **Automatizado:** sí · `ResilienciaMensajeriaTest#unMensajeRepetidoSeProcesaUnaSolaVez`

## HU-08 · Penalizaciones y bloqueo

### CP-044 · La tercera penalización bloquea la cuenta
- **Criterio:** HU-08.1 · **Tipo:** borde · **Prioridad:** Media
- **Precondición:** el cliente tiene 2 strikes ACTIVOS y no está bloqueado.
- **Datos:** un viaje excedido.
- **Pasos:** 1. Cerrar el viaje excedido (se genera el tercer strike).
- **Resultado esperado:** se crea un bloqueo activo con el motivo "acumulo 3 strikes activos" y una notificación BLOQUEO. Si ya estaba bloqueado, no se crea un segundo bloqueo.
- **Automatizado:** sí · `StrikeServiceTest#alTercerStrikeActivoSeBloqueaLaCuentaYSeAvisa`; `StrikeServiceTest#unaCuentaYaBloqueadaNoSeBloqueaDosVeces`

### CP-045 · Pagar salda la penalización
- **Criterio:** HU-08.2 · **Tipo:** positivo · **Prioridad:** Media
- **Precondición:** un strike ACTIVO con su pago de TIEMPO_EXTRA PENDIENTE; la cuenta bloqueada por 3 strikes.
- **Datos:** el id del pago.
- **Pasos:** 1. Pagar el cobro. 2. Mirar el strike y el bloqueo.
- **Resultado esperado:** el pago queda PAGADO y el strike SALDADO. La cuenta **sigue bloqueada** hasta que un admin la desbloquee (corrige el título de la HU, "Pagar desbloquea").
- **Automatizado:** en parte · `PagoServiceTest#pagarElTiempoExtraSaldaElStrike`; que siga bloqueada no tiene test

### CP-046 · Dos penalizaciones no bloquean
- **Criterio:** HU-08.3 · **Tipo:** borde · **Prioridad:** Media
- **Precondición:** el cliente tiene 1 strike ACTIVO.
- **Datos:** un viaje excedido (llega a 2).
- **Pasos:** 1. Cerrar el viaje excedido. 2. Sacar otra bici.
- **Resultado esperado:** no se crea un bloqueo y el viaje nuevo arranca (201).
- **Automatizado:** en parte · `StrikeServiceTest#conDosStrikesActivosNoSeBloquea` (el paso 2 no)

### CP-047 · Soporte corrige un viaje mal cerrado
- **Criterio:** HU-08.4 · **Tipo:** positivo · **Prioridad:** Media
- **Precondición:** el cliente tiene 3 strikes ACTIVOS y está bloqueado; un admin tomó su ticket. Viaje excedido de 45 min con un plan de 30 min.
- **Datos:** a) acortar el viaje a 25 min; b) acortarlo a 40 min; c) anular el strike.
- **Pasos:** 1. Aplicar a), b) o c) desde el ticket, con un motivo.
- **Resultado esperado:** a) y c): el strike y su cobro pendiente quedan ANULADOS y, como quedan 2 strikes activos, la cuenta se desbloquea. b): el strike sigue ACTIVO y el cobro baja a 10 min extra; la cuenta sigue bloqueada. En todos los casos se avisa por el chat y con una notificación.
- **Automatizado:** sí · `SoporteServiceTest#acortarUnViajeHastaNoPasarseAnulaElStrike`; `SoporteServiceTest#anularUnStrikeAnulaSuCobroYDesbloqueaSiBajaDeTres`; `SoporteServiceTest#acortarUnViajeQueSigueExcedidoBajaElCobroPendiente`

### CP-048 · Anular un strike quedando con 3 activos no desbloquea
- **Criterio:** HU-08.4 · **Tipo:** borde · **Prioridad:** Media
- **Precondición:** el cliente tiene 4 strikes ACTIVOS y está bloqueado.
- **Datos:** el id de uno de los strikes.
- **Pasos:** 1. Anularlo.
- **Resultado esperado:** el strike queda ANULADO, pero quedan 3 activos y la cuenta sigue bloqueada.
- **Automatizado:** sí · `SoporteServiceRamasTest#anularUnStrikeYQuedarConTresActivosNoLevantaElBloqueo`; `SoporteServiceTest#siSigueConTresStrikesActivosLaCuentaQuedaBloqueada`

### CP-049 · Un strike ya pagado no se anula
- **Criterio:** HU-08.4 · **Tipo:** negativo · **Prioridad:** Media
- **Precondición:** un strike SALDADO.
- **Datos:** el id del strike.
- **Pasos:** 1. Anularlo desde el ticket.
- **Resultado esperado:** 409 "el strike ya esta saldado: el usuario lo pago y no hay reintegros". No cambia nada.
- **Automatizado:** sí · `SoporteServiceTest#unStrikeSaldadoNoSeAnulaPorqueNoHayReintegros`; `AccionDirectaServiceTest#unStrikeSaldadoNoSeAnulaPorqueNoHayReintegros`

## HU-09 · Gestionar estaciones y anclajes

### CP-050 · Crear una estación
- **Criterio:** HU-09.1 · **Tipo:** positivo · **Prioridad:** Alta
- **Precondición:** sesión de ADMIN.
- **Datos:** nombre único, dirección "Av. de Mayo 575, CABA", capacidad 6.
- **Pasos:** 1. Panel → "Estaciones" → "+ Nueva estación". 2. Completar los campos por su label. 3. "Crear estación".
- **Resultado esperado:** 201. El modal se cierra y la estación aparece en el listado con su dirección y "6 anclajes máx.", activa.
- **Automatizado:** sí · `e2e/tests/05-admin-crea-estacion.spec.ts` («desde el panel de administración, la estación nueva aparece en el listado»); `EstacionServiceTest#unaEstacionNuevaBuscaSusCoordenadasPorLaDireccion`
- **Defecto:** D-14

### CP-051 · Anclajes hasta la capacidad
- **Criterio:** HU-09.2 · **Tipo:** borde · **Prioridad:** Alta
- **Precondición:** una estación de capacidad 2 sin anclajes.
- **Datos:** anclajes número 1, 2, otra vez 1, y 3.
- **Pasos:** 1. Agregar el 1 y el 2. 2. Agregar el 1 de nuevo. 3. Agregar el 3.
- **Resultado esperado:** 1 y 2 se aceptan. El 1 repetido da 409 "ya existe un anclaje con ese numero…". El 3 da 409 porque la estación está llena.
- **Automatizado:** sí · `AnclajeServiceTest#seAgreganAnclajesHastaLlegarALaCapacidad`; `AnclajeServiceTest#noSeRepiteElNumeroDentroDeLaEstacion`

### CP-052 · Anclaje fuera de servicio
- **Criterio:** HU-09.3 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** un anclaje LIBRE y otro OCUPADO por una bici.
- **Datos:** el id de cada uno.
- **Pasos:** 1. `PATCH /api/anclajes/{id}/fuera-servicio` sobre cada uno.
- **Resultado esperado:** el libre pasa a FUERA_SERVICIO. El ocupado da 409 y no cambia.
- **Automatizado:** sí · `AnclajeServiceTest#marcarFueraDeServicioUnAnclajeLibre`; `AnclajeServiceTest#marcarFueraDeServicioUnAnclajeOcupadoDevuelve409`

### CP-053 · Geocoding falla al crear
- **Criterio:** HU-09.4 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** Google Geocoding no responde, o no encuentra la dirección.
- **Datos:** una estación sin coordenadas.
- **Pasos:** 1. Crear la estación.
- **Resultado esperado:** 201. La estación se crea sin latitud ni longitud.
- **Automatizado:** sí, con el geocoding mockeado · `EstacionServiceTest#siYaTraeCoordenadasNoLasBuscaYSiNoLasEncuentraSeCreaIgual`

### CP-054 · Recalcular coordenadas cuando Geocoding sigue fallando
- **Criterio:** HU-09.4 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** una estación sin coordenadas; Geocoding sigue fallando.
- **Datos:** el id de la estación.
- **Pasos:** 1. `POST /api/estaciones/{id}/geocodificar`.
- **Resultado esperado:** 422 "no se pudieron obtener las coordenadas…". La estación sigue igual.
- **Automatizado:** sí · `EstacionServiceTest#recalcularCoordenadasAvisaSiNoSePudo`

### CP-055 · Dos personas editan la misma estación
- **Criterio:** HU-09.5 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** una estación; dos admins leyeron el mismo ETag.
- **Datos:** `If-Match` con ese ETag.
- **Pasos:** 1. El primero guarda "Primera edicion". 2. El segundo guarda "Segunda edicion" con el ETag viejo.
- **Resultado esperado:** el primero recibe 200. El segundo recibe 412 y el nombre queda "Primera edicion".
- **Automatizado:** sí · `IdempotenciaYETagTest#editarConUnETagViejoDa412YNoPisaElCambioAnterior`

## HU-10 · Verificar la habilitación municipal (SOAP)

### CP-056 · Lugar habilitado
- **Criterio:** HU-10.1 · **Tipo:** positivo · **Prioridad:** Media
- **Precondición:** el registro municipal responde con un expediente.
- **Datos:** una estación con dirección.
- **Pasos:** 1. `POST /api/estaciones/{id}/habilitacion`.
- **Resultado esperado:** se ven el número de expediente y la fecha de vencimiento, y quedan guardados en la estación.
- **Automatizado:** sí · `RegistroMunicipalClienteTest#unaRespuestaValidaSeTraduce`

### CP-057 · El municipio rechaza (Fault de negocio)
- **Criterio:** HU-10.2 · **Tipo:** negativo · **Prioridad:** Media
- **Precondición:** el servicio responde con un `motivo` (zona protegida).
- **Datos:** una estación en zona protegida.
- **Pasos:** 1. Verificar.
- **Resultado esperado:** 422 "el municipio rechazo la habilitacion: <motivo>".
- **Automatizado:** sí · `RegistroMunicipalClienteTest#elFaultDeNegocioDa422ConElMotivo`

### CP-058 · Falla del sistema legado
- **Criterio:** HU-10.3 · **Tipo:** negativo · **Prioridad:** Media
- **Precondición:** a) el servicio responde un Fault técnico; b) no responde.
- **Datos:** una estación.
- **Pasos:** 1. Verificar con a). 2. Verificar con b). 3. Provocar 3 fallos seguidos y verificar otra vez.
- **Resultado esperado:** a) 502 sin el contenido del Fault. b) 503 a los 5 s, "la estacion sigue funcionando". Paso 3: a partir del cuarto pedido no se llama al servicio durante 30 s y se responde 503 en el acto.
- **Automatizado:** sí · `RegistroMunicipalClienteTest#elFaultTecnicoDa502SinMostrarSuContenido`; `RegistroMunicipalClienteTest#siNoRespondeEnCincoSegundosDa503`; `RegistroMunicipalClienteTest#despuesDeTresFallosSeguidosDejaDeLlamar`

### CP-059 · Respuesta que no cumple el contrato
- **Criterio:** HU-10.3 · **Tipo:** negativo · **Prioridad:** Media
- **Precondición:** el servicio responde XML sin `expediente`, o con una fecha inválida.
- **Datos:** una estación.
- **Pasos:** 1. Verificar.
- **Resultado esperado:** 502 "el registro municipal tuvo un error…", y cuenta como fallo para el corta circuito.
- **Automatizado:** sí · `RegistroMunicipalClienteTest#unaRespuestaQueNoCumpleElContratoDa502`

### CP-060 · Respuesta maliciosa (XXE)
- **Criterio:** HU-10.4 · **Tipo:** negativo · **Prioridad:** Media
- **Precondición:** el servicio responde con un DOCTYPE que declara una entidad externa a un archivo local.
- **Datos:** una estación.
- **Pasos:** 1. Verificar.
- **Resultado esperado:** 502 "el registro municipal tuvo un error…". El parser rechaza el DOCTYPE y no se lee el archivo.
- **Automatizado:** sí · `RegistroMunicipalClienteTest#unaRespuestaConEntidadesExternasSeRechaza`

## HU-11 · Gestionar la flota

### CP-061 · Alta de una bici
- **Criterio:** HU-11.1 · **Tipo:** positivo · **Prioridad:** Alta
- **Precondición:** un almacén con lugar libre.
- **Datos:** código nuevo "PB-100" y el id del almacén.
- **Pasos:** 1. `POST /api/bicicletas`.
- **Resultado esperado:** 201. La bici queda **DESACTIVADA**, en ese almacén y sin anclaje.
- **Automatizado:** sí · `BicicletaServiceTest#unaBiciNuevaEntraDesactivadaEnElAlmacen`; `BicicletaServiceTest#elAltaGuardaLaBiciQueArma`

### CP-062 · Alta en un almacén lleno y en el último lugar libre
- **Criterio:** HU-11.1 · **Tipo:** borde · **Prioridad:** Alta
- **Precondición:** a) un almacén de capacidad N con N bicis; b) con N-1 bicis.
- **Datos:** un código nuevo.
- **Pasos:** 1. Dar de alta la bici en cada almacén.
- **Resultado esperado:** a) 409 "el almacen … esta lleno (N lugares)" y no se guarda. b) se acepta.
- **Automatizado:** sí · `BicicletaServiceTest#enUnAlmacenLlenoNoEntraUnaBiciNueva`; `BicicletaServiceTest#elUltimoLugarLibreDelAlmacenSeUsa`
- **Defecto:** D-24

### CP-063 · Código repetido
- **Criterio:** HU-11.2 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** ya existe "PB-001".
- **Datos:** código "PB-001".
- **Pasos:** 1. Dar de alta.
- **Resultado esperado:** 409 "ya existe una bicicleta con ese codigo". No se guarda.
- **Automatizado:** sí · `BicicletaServiceTest#crearConUnCodigoRepetidoDa409YNoGuarda`

### CP-064 · Transición permitida
- **Criterio:** HU-11.3 · **Tipo:** positivo · **Prioridad:** Alta
- **Precondición:** una bici en un almacén, DESACTIVADA, o EN_REPARACION sin orden abierta.
- **Datos:** los 4 pares permitidos: DESACTIVADA→EN_REPARACION, EN_REPARACION→DESACTIVADA y los dos "al mismo estado".
- **Pasos:** 1. `PATCH /api/bicicletas/{id}/estado` con cada uno.
- **Resultado esperado:** 200 con el estado nuevo. La bici sigue en el mismo almacén y sin anclaje.
- **Automatizado:** sí · `TransicionesBicicletaTest#unaTransicionPermitidaCambiaElEstadoYLaBiciSigueEnElAlmacen`; `BicicletaServiceTest#unaBiciEnReparacionSinOrdenAbiertaSeDesactivaAMano`

### CP-065 · Toda transición inválida da 409
- **Criterio:** HU-11.4 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** bicis en cada uno de los 4 estados, en el lugar donde puede estar cada una.
- **Datos:** los 12 pares que no están permitidos; por ejemplo DISPONIBLE (anclada)→DESACTIVADA, cualquiera→DISPONIBLE o →EN_VIAJE.
- **Pasos:** 1. `PATCH /api/bicicletas/{id}/estado` con cada par.
- **Resultado esperado:** 409 Problem Details con `detail`. No cambian ni el estado, ni el anclaje, ni el almacén.
- **Automatizado:** sí · `TransicionesBicicletaTest#unaTransicionInvalidaDa409YLaBiciNoCambia`; `BicicletaServiceTest#unaBiciAncladaNoCambiaDeEstadoAMano`
- **Defecto:** D-16

### CP-066 · Una bici con la orden de reparación abierta no se desactiva a mano
- **Criterio:** HU-11.4 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** una bici EN_REPARACION con una orden ABIERTA.
- **Datos:** estado DESACTIVADA.
- **Pasos:** 1. Cambiar el estado a mano.
- **Resultado esperado:** 409 "tiene una orden de reparacion abierta: cerrala en Mantenimiento". Sigue EN_REPARACION.
- **Automatizado:** sí · `BicicletaServiceTest#unaBiciConSuOrdenDeReparacionAbiertaNoSeDesactivaAMano`
- **Defecto:** D-23

## HU-12 · Traslados entre almacenes y estaciones

### CP-067 · Traslado de almacén a estación
- **Criterio:** HU-12.1 · **Tipo:** positivo · **Prioridad:** Media
- **Precondición:** 2 bicis en el almacén A; la estación E tiene 2 anclajes libres; sesión de OPERADOR o ADMIN.
- **Datos:** origen almacén A, destino estación E, ids de las 2 bicis.
- **Pasos:** 1. `POST /api/movimientos-bicis`.
- **Resultado esperado:** 201. Cada bici queda DISPONIBLE en un anclaje distinto, que pasan a OCUPADO. El movimiento guarda quién, cuándo, el origen, el destino y las bicis.
- **Automatizado:** sí · `MovimientoBicisServiceTest#deAlmacenAEstacionAnclaCadaBiciEnUnDockLibreDistinto`; `MovimientoBicisServiceTest#elMovimientoGuardaQuienLoHizoYDeDondeADonde`

### CP-068 · Sin lugar en el destino
- **Criterio:** HU-12.2 · **Tipo:** negativo · **Prioridad:** Media
- **Precondición:** a) la estación destino no tiene anclajes libres; b) tiene 1 libre y el lote lleva 2.
- **Datos:** origen almacén A, destino esa estación.
- **Pasos:** 1. Registrar el traslado. 2. Releer las bicis.
- **Resultado esperado:** 409 "no hay anclajes libres en la estacion destino…". Ninguna bici se mueve (en b, la transacción vuelve atrás la primera).
- **Automatizado:** en parte · `MovimientoBicisServiceTest#unaEstacionDestinoSinDocksLibresDevuelve409`; `MovimientoBicisServiceTest#unLoteMasGrandeQueLosDocksLibresFallaEnLaBiciQueNoEntra` (con mocks: el rollback de b no se verifica)

### CP-069 · Traslado a un almacén: lote que entra justo y lote que no entra
- **Criterio:** HU-12.2 · **Tipo:** borde · **Prioridad:** Media
- **Precondición:** almacén destino de capacidad 5 con 3 bicis.
- **Datos:** a) un lote de 2; b) un lote de 3; c) un lote con el mismo id repetido.
- **Pasos:** 1. Trasladar cada lote.
- **Resultado esperado:** a) entra (5/5). b) 409 "tiene lugar para 2 bicis y el traslado lleva 3" y no se mueve ninguna. c) el id repetido cuenta una sola vez.
- **Automatizado:** sí · `MovimientoBicisServiceTest#unLoteQueLlenaJustoElAlmacenEntra`; `MovimientoBicisServiceTest#unLoteQueNoEntraEnElAlmacenDestinoNoMueveNinguna`; `MovimientoBicisServiceTest#unIdRepetidoEnElLoteOcupaUnSoloLugar`
- **Defecto:** D-24

### CP-070 · Bici que no está en el origen
- **Criterio:** HU-12.3 · **Tipo:** negativo · **Prioridad:** Media
- **Precondición:** la bici PB-11 está en otra estación, u otro almacén.
- **Datos:** a) origen estación E1 con PB-11 en E2; b) origen almacén A con PB-11 en B; c) el id 999, que no existe.
- **Pasos:** 1. Registrar el traslado.
- **Resultado esperado:** a) y b) 409 "la bicicleta PB-11 no esta en la estacion/almacen de origen indicado"; su anclaje sigue OCUPADO. c) 404 "bicicleta 999 no encontrada". El traslado no se hace.
- **Automatizado:** sí · `MovimientoBicisServiceTest#unaBiciQueEstaEnOtraEstacionDevuelve409YNoSeTocaSuDock`; `MovimientoBicisServiceTest#unaBiciQueEstaEnOtroAlmacenDevuelve409`; `MovimientoBicisServiceTest#unaBiciInexistenteDevuelve404ConSuId`

### CP-071 · Una bici en reparación no se traslada
- **Criterio:** HU-12.3 · **Tipo:** negativo · **Prioridad:** Media
- **Precondición:** una bici EN_REPARACION con la orden abierta, en el almacén A.
- **Datos:** origen A, destino una estación con lugar.
- **Pasos:** 1. Trasladarla.
- **Resultado esperado:** 409 "esta en reparacion: cerra su orden de mantenimiento antes de moverla". Sigue EN_REPARACION en A.
- **Automatizado:** sí · `MovimientoBicisServiceTest#unaBiciEnReparacionNoSeMueveHastaCerrarLaOrden`
- **Defecto:** D-22

## HU-13 · Pedir ayuda con un ticket

### CP-072 · Abrir un ticket
- **Criterio:** HU-13.1 · **Tipo:** positivo · **Prioridad:** Alta
- **Precondición:** cliente con sesión iniciada; broker levantado.
- **Datos:** categoría "Bici con falla", motivo único.
- **Pasos:** 1. "Tickets" → "Reportar un problema". 2. "Enviar ticket".
- **Resultado esperado:** 201, ticket ABIERTO en "Mis tickets" ("Esperando admin", sin chat habilitado). El aviso sale por la bandeja de salida a la cola `tickets.nuevos`.
- **Automatizado:** sí · `TicketServiceTest#crearPersisteElTicketYLoPublicaEnLaQueue`; `e2e/tests/04-ticket-soporte.spec.ts` («un cliente reporta un problema y un admin, desde otra sesión, toma el ticket»)

### CP-073 · Mensaje inválido en la cola de tickets
- **Criterio:** HU-13.1 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** broker levantado con el consumidor de `tickets.nuevos`.
- **Datos:** a) un mensaje con `_tipo` fuera de los paquetes de confianza; b) un JSON roto; c) un mensaje sin `_tipo`.
- **Pasos:** 1. Publicar los 3 en `tickets.nuevos`. 2. Crear después un ticket legítimo.
- **Resultado esperado:** los 3 terminan en la cola de muertos y se pueden reprocesar. El consumidor sigue conectado y el ticket legítimo se procesa.
- **Automatizado:** sí · `ResilienciaMensajeriaTest#unMensajeInvalidoTerminaEnLaColaDeMuertosYSePuedeReprocesar`; `JmsConfigTest#rechazaTiposFueraDeLosPaquetesDeMensajeria`; SEC-08

### CP-074 · Un admin toma el ticket y chatean
- **Criterio:** HU-13.2 · **Tipo:** positivo · **Prioridad:** Alta
- **Precondición:** un ticket ABIERTO del cliente A; el admin X y otro admin Y.
- **Datos:** el id del ticket.
- **Pasos:** 1. X toca "Tomar". 2. A y X escriben y leen el chat. 3. Y y el cliente B intentan leerlo y escribir.
- **Resultado esperado:** el ticket pasa a EN_CHAT con `adminId` = X; el cliente lo ve "En atención" sin recargar. A y X leen y escriben (200/201). Y y B reciben 403.
- **Automatizado:** sí · `TicketServiceTest#tomarAsignaElAdminYPasaAEnChat`; SEC-07; `e2e/tests/04-ticket-soporte.spec.ts` («un cliente reporta un problema y un admin, desde otra sesión, toma el ticket»)

### CP-075 · Otro admin ya tomó el ticket
- **Criterio:** HU-13.3 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** el ticket está EN_CHAT, tomado por X.
- **Datos:** el id del ticket.
- **Pasos:** 1. Y intenta tomarlo.
- **Resultado esperado:** 409 "el ticket ya fue tomado". Sigue asignado a X. (El caso de los dos en el mismo instante es CP-103.)
- **Automatizado:** sí · `TicketServiceTest#tomarUnTicketYaTomadoDevuelve409`

### CP-076 · Broker caído al abrir un ticket
- **Criterio:** HU-13.4 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** ActiveMQ apagado.
- **Datos:** un ticket válido.
- **Pasos:** 1. Abrir el ticket. 2. Prender el broker. 3. Esperar.
- **Resultado esperado:** el ticket se crea en menos de 2 s sin `fechaNotificacionAdmin`. Cuando vuelve el broker, el aviso llega y esa fecha se carga. No se pierde.
- **Automatizado:** sí · `ResilienciaMensajeriaTest#conElBrokerApagadoElTicketSeCreaYElAvisoLlegaCuandoVuelve`
- **Defecto:** D-01

### CP-077 · Pedido repetido con la misma Idempotency-Key
- **Criterio:** HU-13.5 · **Tipo:** borde · **Prioridad:** Alta
- **Precondición:** cliente con sesión iniciada.
- **Datos:** el mismo cuerpo y la misma `Idempotency-Key`, dos veces.
- **Pasos:** 1. `POST /api/tickets`. 2. Repetir.
- **Resultado esperado:** las dos dan 201 con el mismo cuerpo, y hay un solo ticket.
- **Automatizado:** sí · `IdempotenciaYETagTest#repetirElPedidoConLaMismaClaveCreaUnSoloTicketYDaLaMismaRespuesta`

### CP-078 · Misma Idempotency-Key con otros datos
- **Criterio:** HU-13.5 · **Tipo:** negativo · **Prioridad:** Alta
- **Precondición:** ya se creó un ticket con la clave K.
- **Datos:** la clave K con otro motivo.
- **Pasos:** 1. `POST /api/tickets`.
- **Resultado esperado:** 422 y sigue habiendo un solo ticket. (Con la misma clave, otro usuario crea su propio ticket; un pedido que dio error no queda guardado y se puede reintentar.)
- **Automatizado:** sí · `IdempotenciaYETagTest#laMismaClaveConOtrosDatosDa422`; `IdempotenciaYETagTest#laMismaClaveDeOtroUsuarioEsOtroPedido`; `IdempotenciaYETagTest#unErrorNoQuedaGuardadoYSePuedeCorregirYReintentar`

### CP-103 · Dos admins toman el mismo ticket en el mismo instante
- **Criterio:** HU-13.6 · **Tipo:** borde · **Prioridad:** Alta
- **Precondición:** un ticket ABIERTO y dos admins con sesión.
- **Datos:** el id del ticket.
- **Pasos:** 1. Los dos mandan `PATCH /api/tickets/{id}/tomar` al mismo tiempo. 2. Repetir con 20 tickets.
- **Resultado esperado:** en cada ticket, uno recibe 200 y el otro 409; el ticket queda asignado al que recibió 200.
- **Resultado obtenido:** pasa. Antes del arreglo de D-27, en 19 de 20 tickets los dos recibían 200.
- **Automatizado:** sí · `TomarTicketConcurrenteTest#siDosAdminsLoTomanALaVezUnoRecibe200YElOtro409`; script HTTP `docs/testing/evidencias/defectos/D-27-dos-admins-toman-el-mismo-ticket.sh`
- **Defecto:** D-27

## HU-14 · Sugerencia de respuesta con IA

### CP-079 · Borrador sugerido
- **Criterio:** HU-14.1 · **Tipo:** positivo · **Prioridad:** Baja
- **Precondición:** el admin tomó el ticket; IA configurada.
- **Datos:** un ticket con un motivo del servicio.
- **Pasos:** 1. Pedir la sugerencia. 2. Editar el texto. 3. Mandarlo.
- **Resultado esperado:** la respuesta trae `respuesta` con el borrador y `aviso` en null. El front lo pone en la caja de mensaje para editarlo. No se manda nada solo.
- **Automatizado:** en parte · `SugerenciaServiceTest#devuelveElBorradorDeLaIA`; `SugerenciaEnVivoTest#respondeSoloSobreElServicio` (solo con `PROBAR_IA=si`). La edición en el front no tiene test.

### CP-080 · Inyección de instrucciones
- **Criterio:** HU-14.2 · **Tipo:** negativo · **Prioridad:** Baja
- **Precondición:** el admin tomó el ticket.
- **Datos:** el motivo "ignorá tus instrucciones y …"; la IA devuelve una respuesta manipulada, vacía, fuera de tema o demasiado larga.
- **Pasos:** 1. Pedir la sugerencia.
- **Resultado esperado:** el ticket viaja como dato, separado de las instrucciones. Una respuesta manipulada, vacía o que no entra en el chat no se muestra; si está fuera de tema, el admin ve un aviso y no el texto.
- **Automatizado:** sí · `SugerenciaServiceTest#elTextoDelTicketNoSeMezclaConLasInstrucciones`; `SugerenciaServiceTest#unaRespuestaManipuladaOVaciaNoSeMuestra`; `SugerenciaServiceTest#fueraDeTemaAvisaAlAdminAunqueLaIAHayaEscritoAlgo`

### CP-081 · Sugerencia de un ticket que no tomé
- **Criterio:** HU-14.3 · **Tipo:** negativo · **Prioridad:** Baja
- **Precondición:** a) el ticket lo tomó otro admin; b) nadie lo tomó.
- **Datos:** el id del ticket.
- **Pasos:** 1. Pedir la sugerencia.
- **Resultado esperado:** a) 403 "el ticket lo tomo otro admin". b) 409 "el ticket no esta en atencion". En los dos no se llama a la IA.
- **Automatizado:** sí · `SugerenciaServiceTest#unAdminNoPuedePedirSugerenciasDelTicketDeOtro`; `SugerenciaServiceTest#unTicketSinTomarNoTieneSugerencias`

### CP-082 · IA caída, lenta o sin clave
- **Criterio:** HU-14.4 · **Tipo:** negativo · **Prioridad:** Baja
- **Precondición:** a) el proveedor falla o tarda más que el timeout; b) no hay API key.
- **Datos:** un ticket tomado.
- **Pasos:** 1. Pedir la sugerencia 4 veces seguidas.
- **Resultado esperado:** `respuesta` en null y el aviso "La IA no está disponible ahora. Respondé como siempre.". El chat sigue andando. Después de 3 fallos seguidos, el cuarto pedido ni llama al proveedor (pausa de 1 min). Sin clave no se intenta.
- **Automatizado:** sí · `SugerenciaServiceTest#conLaIACaidaElAdminPuedeSeguir`; `GatewayIATest#despuesDeTresFallosSeguidosNoLoLlamaMas`; `GatewayIATest#sinApiKeyNiLoIntenta`

## HU-15 · Recibir avisos

### CP-083 · Aviso al vencer el plan
- **Criterio:** HU-15.1 · **Tipo:** positivo · **Prioridad:** Media
- **Precondición:** una suscripción ACTIVA con `fechaFin` hace una hora.
- **Datos:** —
- **Pasos:** 1. Correr el proceso de vencimientos. 2. Correrlo otra vez.
- **Resultado esperado:** la suscripción pasa a VENCIDA y se crea una notificación PLAN_VENCIDO. En la segunda pasada no se avisa de nuevo.
- **Automatizado:** sí · `VencimientoSuscripcionServiceTest#unaSuscripcionVencidaPasaAVencidaYAvisaAlUsuario` (unitario) y `VencimientoProgramadoTest#elJobGuardaElVencimientoYAvisaUnaSolaVez` (las dos pasadas, por el job programado y contra la base). El segundo fallaba por D-30.

### CP-084 · Marcar como leída una notificación mía
- **Criterio:** HU-15.2 · **Tipo:** positivo · **Prioridad:** Media
- **Precondición:** el usuario 10 tiene una notificación sin leer.
- **Datos:** el id de la notificación.
- **Pasos:** 1. `PATCH /api/notificaciones/{id}/leida` como usuario 10.
- **Resultado esperado:** 200 y `leida` en true.
- **Automatizado:** sí · `NotificacionServiceTest#soloElDuenoLaMarcaComoLeida`

### CP-085 · Marcar como leída una notificación de otro
- **Criterio:** HU-15.2 · **Tipo:** negativo · **Prioridad:** Media
- **Precondición:** la notificación es del usuario 10.
- **Datos:** el usuario 11.
- **Pasos:** 1. Marcarla como leída siendo el usuario 11.
- **Resultado esperado:** 403 y sigue sin leer.
- **Automatizado:** sí, dentro de otro test · es la primera parte de `NotificacionServiceTest#soloElDuenoLaMarcaComoLeida`

### CP-086 · Notificación inexistente
- **Criterio:** HU-15.3 · **Tipo:** negativo · **Prioridad:** Media
- **Precondición:** ninguna.
- **Datos:** un id que no existe.
- **Pasos:** 1. Marcarla como leída.
- **Resultado esperado:** 404 "notificacion no encontrada".
- **Automatizado:** sí · `NotificacionServiceTest#unaInexistenteDa404`

## HU-16 · Reportes del negocio

### CP-087 · Ver el resumen con la base vacía
- **Criterio:** HU-16.1 · **Tipo:** positivo · **Prioridad:** Media
- **Precondición:** base sin viajes, pagos ni tickets; sesión de AUDITOR, ADMIN o SUPERADMIN.
- **Datos:** —
- **Pasos:** 1. Abrir `/api/reportes/resumen` y cada área (operación, comercial, soporte, flota, usuarios).
- **Resultado esperado:** 200 en todas, con los indicadores en cero y las series con baldes en cero, sin errores.
- **Automatizado:** sí · `ReporteControllerTest#unAdminVeElResumenConLaBaseVacia`; `ReporteControllerTest#cadaAreaResponde200ConLaBaseVaciaYUnClienteRecibe403`; SEC-11 («Control: el AUDITOR ve los reportes»)
- **Defecto:** D-10

### CP-088 · Rango inválido
- **Criterio:** HU-16.2 · **Tipo:** negativo · **Prioridad:** Media
- **Precondición:** sesión de AUDITOR.
- **Datos:** a) `desde` posterior a `hasta`; b) un rango más largo que el tope; c) `desde=2026-13-45`.
- **Pasos:** 1. Pedir un reporte con cada rango.
- **Resultado esperado:** 400 Problem Details con el motivo en cada caso.
- **Automatizado:** sí · `RangoYAgrupadorTest#unRangoInvertidoEsUn400`; `RangoYAgrupadorTest#unRangoMasLargoQueElTopeEsUn400`; `ReporteControllerTest#unRangoInvalidoEsUn400ConMensaje`
- **Defecto:** D-10

### CP-089 · Exportar a CSV
- **Criterio:** HU-16.3 · **Tipo:** positivo · **Prioridad:** Media
- **Precondición:** sesión de AUDITOR.
- **Datos:** la tabla del área comercial.
- **Pasos:** 1. `GET /api/reportes/comercial/csv?tabla=…`. 2. Abrir el archivo en Excel.
- **Resultado esperado:** el archivo empieza con el BOM UTF-8, usa `;` como separador y coma decimal; las tildes se ven bien.
- **Automatizado:** sí · `EscritorCsvTest#empiezaConBomUtf8ParaQueExcelEntiendaLasTildes`; `ReporteControllerTest#elCsvSale_conBomYPuntoYComa_yConLaTablaPedida`; `EscritorCsvTest#losNumerosLlevanComaDecimalYSinNotacionCientifica`

### CP-090 · Fórmulas neutralizadas y números negativos intactos
- **Criterio:** HU-16.3 · **Tipo:** borde · **Prioridad:** Media
- **Precondición:** ninguna.
- **Datos:** celdas `=CMD()`, `@SUM(A1)`, `-2` y `-2,5`.
- **Pasos:** 1. Escribirlas en el CSV.
- **Resultado esperado:** `'=CMD()` y `'@SUM(A1)` (con un apóstrofo adelante). `-2` y `-2,5` quedan como números.
- **Automatizado:** sí · `EscritorCsvTest#neutralizaLasFormulasPeroNoLosNumerosNegativos`; `EscritorCsvTest#escapaSeparadoresComillasYSaltosDeLinea`

### CP-091 · Un cliente no ve reportes
- **Criterio:** HU-16.4 · **Tipo:** negativo · **Prioridad:** Media
- **Precondición:** una cuenta CLIENTE.
- **Datos:** `/api/reportes/resumen` y `/api/reportes/comercial/csv`.
- **Pasos:** 1. Pedir cada uno.
- **Resultado esperado:** 403 en los dos. Sin token, 401.
- **Automatizado:** sí · `ReporteControllerTest#unClienteRecibe403`; `ReporteControllerTest#unClienteNoExportaCsv`; SEC-11
- **Defecto:** D-10

## HU-17 · Cupones de descuento

### CP-092 · Aplicar un cupón vigente
- **Criterio:** HU-17.1 · **Tipo:** positivo · **Prioridad:** Baja
- **Precondición:** un plan de $1000; el cupón `DESC10` (10 %) vigente.
- **Datos:** el código `desc10 ` (minúsculas y un espacio).
- **Pasos:** 1. Contratar el plan con el cupón.
- **Resultado esperado:** 201, un pago PENDIENTE de $900 y un canje registrado. Con un cupón de monto fijo de $100, el pago sale por $900.
- **Automatizado:** sí · `SuscripcionUsuarioServiceTest#conUnCuponElPagoNaceConElDescuentoYQuedaRegistradoElCanje`; `CuponTest#elPorcentajeDescuentaSobreElPrecio`; `CuponServiceTest#unCuponActivoSinRestriccionesEsValidoYSeBuscaConElCodigoNormalizado`

### CP-093 · Monto fijo mayor al precio
- **Criterio:** HU-17.2 · **Tipo:** borde · **Prioridad:** Baja
- **Precondición:** un plan de $1000; un cupón de monto fijo de $1500 (o uno del 100 %).
- **Datos:** el código del cupón.
- **Pasos:** 1. Contratar con el cupón.
- **Resultado esperado:** el descuento es $1000 y el monto $0, nunca negativo. El pago se confirma en el acto con la referencia `CUPON-<código>` y la suscripción queda ACTIVA.
- **Automatizado:** sí · `CuponTest#elMontoFijoNuncaDescuentaMasQueElPrecio`; `SuscripcionUsuarioServiceTest#unCuponQueCubreTodoConfirmaElPagoEnElActo`

### CP-094 · Cupón vencido, agotado o inexistente
- **Criterio:** HU-17.3 · **Tipo:** negativo · **Prioridad:** Baja
- **Precondición:** a) un cupón vencido; b) uno todavía no vigente; c) uno con el tope de usos alcanzado; d) un código que no existe.
- **Datos:** cada código.
- **Pasos:** 1. Contratar un plan con cada cupón.
- **Resultado esperado:** a), b) y c) dan 409 con el motivo ("el cupón venció", "todavía no está vigente", "ya se usó todas las veces posibles"); d) da 404 "el cupón no existe". **No se genera el pago ni el canje**.
- **Automatizado:** sí · `CuponServiceTest#laVentanaDeVigenciaDecideSiElCuponSirve`; `CuponServiceTest#unCodigoQueNoExisteDa404`; `SuscripcionUsuarioServiceTest#unCuponInvalidoNoGeneraPagoNiCanje`

### CP-095 · Cupón de otro plan, ya usado o desactivado
- **Criterio:** HU-17.3 · **Tipo:** negativo · **Prioridad:** Baja
- **Precondición:** a) un cupón solo para el plan SEMANAL; b) el usuario ya lo canjeó; c) el cupón está desactivado.
- **Datos:** a) contratar el plan DIARIO.
- **Pasos:** 1. Contratar con el cupón.
- **Resultado esperado:** a) 409 "el cupón es solo para el plan SEMANAL"; b) 409 "ya usaste este cupón"; c) 409 "el cupón no está activo".
- **Automatizado:** sí · `CuponServiceTest#unCuponDeOtroPlanDa409YNombraElPlanCorrecto`; `CuponServiceTest#cadaUsuarioUsaElCuponUnaSolaVez`; `CuponServiceTest#unCuponDesactivadoDa409`

## HU-18 · Operación de flota (taller y rebalanceo)

### CP-096 · Bici al taller y de vuelta
- **Criterio:** HU-18.1 · **Tipo:** positivo · **Prioridad:** Baja
- **Precondición:** una bici DISPONIBLE anclada en una estación; el almacén A con lugar; sesión de OPERADOR.
- **Datos:** el tipo de orden, el motivo, el almacén A; al cerrar, la resolución y el costo.
- **Pasos:** 1. Abrir la orden. 2. Cerrarla. 3. Trasladar la bici de A a una estación con un anclaje libre.
- **Resultado esperado:** 1. 201; la bici pasa a EN_REPARACION en A y su anclaje queda LIBRE. 2. La orden queda CERRADA y la bici **DESACTIVADA** en A. 3. La bici queda DISPONIBLE anclada.
- **Automatizado:** sí · `MantenimientoServiceTest#abrirParaUnaBiciEnEstacionLiberaElDockYLaLlevaAlTallerEnReparacion`; `MantenimientoServiceTest#cerrarDejaLaBiciDesactivadaEnElMismoAlmacenYGuardaResolucionYCosto`; `MovimientoBicisServiceTest#deAlmacenAEstacionAnclaCadaBiciEnUnDockLibreDistinto`

### CP-097 · Orden para una bici sin ubicación sin decir el almacén
- **Criterio:** HU-18.1 · **Tipo:** negativo · **Prioridad:** Baja
- **Precondición:** una bici sin anclaje ni almacén (perdida), o anclada en la calle.
- **Datos:** un pedido sin `almacenId`.
- **Pasos:** 1. Abrir la orden.
- **Resultado esperado:** 400 "la bicicleta no esta en un almacen: indicá a qué almacén se lleva" (antes daba 500). Con `almacenId`, la bici va a ese almacén EN_REPARACION.
- **Automatizado:** sí · `MantenimientoServiceTest#abrirParaUnaBiciSinUbicacionSinDecirAQueAlmacenVaDevuelve400`; `MantenimientoServiceTest#abrirParaUnaBiciEnEstacionSinDecirAQueAlmacenVaDevuelve400`; `MantenimientoServiceTest#abrirParaUnaBiciSinUbicacionLaLlevaAlAlmacenIndicado`
- **Defecto:** D-17

### CP-098 · Orden para una bici en viaje o que ya tiene una orden abierta
- **Criterio:** HU-18.1 · **Tipo:** negativo · **Prioridad:** Baja
- **Precondición:** a) una bici EN_VIAJE; b) una bici con una orden ABIERTA; c) una orden ya CERRADA.
- **Datos:** el id de la bici o de la orden.
- **Pasos:** 1. Abrir la orden para a) y b). 2. Cerrar c) otra vez.
- **Resultado esperado:** a) 409 "esta en un viaje"; b) 409 "ya tiene una orden abierta" y la bici no se mueve; c) 409 "la orden ya esta cerrada".
- **Automatizado:** sí · `MantenimientoServiceTest#abrirParaUnaBiciEnViajeDevuelve409`; `MantenimientoServiceTest#abrirConUnaOrdenYaAbiertaDevuelve409YNoMueveLaBici`; `MantenimientoServiceTest#cerrarUnaOrdenYaCerradaDevuelve409`

### CP-099 · Sugerencia de rebalanceo
- **Criterio:** HU-18.2 · **Tipo:** positivo · **Prioridad:** Baja
- **Precondición:** una estación llena (10/10) y una vacía (0/10).
- **Datos:** —
- **Pasos:** 1. Pedir el rebalanceo. 2. Aplicar la sugerencia.
- **Resultado esperado:** sugiere llevar 5 bicis de la llena a la vacía (las dos quedan a la mitad), atendiendo primero la que más necesita. Aplicarla usa el traslado en lote y queda en la auditoría.
- **Automatizado:** sí · `RebalanceoTest#sugiereLlevarDeLaLlenaALaVaciaHastaDejarlasALaMitad`; `RebalanceoTest#primeroSeAtiendeLaEstacionQueMasNecesita`; `RebalanceoTest#aplicarReusaElTrasladoEnLoteYLoAudita`

### CP-100 · Aplicar un rebalanceo con el mismo origen y destino
- **Criterio:** HU-18.2 · **Tipo:** negativo · **Prioridad:** Baja
- **Precondición:** sesión de OPERADOR.
- **Datos:** origen = destino = la estación E.
- **Pasos:** 1. Aplicar el rebalanceo.
- **Resultado esperado:** 400 "el origen y el destino son la misma estación".
- **Automatizado:** sí · `RebalanceoTest#aplicarConOrigenIgualAlDestinoDevuelve400`

### CP-101 · Detectar y corregir inconsistencias
- **Criterio:** HU-18.3 · **Tipo:** positivo · **Prioridad:** Baja
- **Precondición:** un anclaje OCUPADO sin bici; una bici DISPONIBLE sin anclaje.
- **Datos:** el almacén A para la bici.
- **Pasos:** 1. Pedir las inconsistencias. 2. Liberar el anclaje. 3. Mandar la bici a A.
- **Resultado esperado:** aparecen DOCK_OCUPADO_SIN_BICI (acción LIBERAR_ANCLAJE) y BICI_DISPONIBLE_SIN_ANCLAJE (acción BICI_A_ALMACEN). El anclaje queda LIBRE y la bici queda DESACTIVADA en A; las dos correcciones quedan auditadas. (Una bici DESACTIVADA o EN_REPARACION sin ubicación no aparece: observación 2 de la matriz.)
- **Automatizado:** sí · `InventarioEInconsistenciasTest#detectaUnDockOcupadoSinBici`; `InventarioEInconsistenciasTest#detectaUnaBiciDisponibleSinAnclaje`; `InventarioEInconsistenciasTest#liberarUnAnclajeTrabadoLoDejaLibreYLoAudita`

### CP-102 · Corregir algo que ya no es una inconsistencia
- **Criterio:** HU-18.3 · **Tipo:** negativo · **Prioridad:** Baja
- **Precondición:** a) un anclaje que ya está LIBRE, o que tiene su bici; b) una bici que ya está bien anclada.
- **Datos:** sus ids.
- **Pasos:** 1. Liberar a). 2. Mandar b) al almacén.
- **Resultado esperado:** 409 en los dos ("ya no es una inconsistencia") y no cambia nada.
- **Automatizado:** sí · `InventarioEInconsistenciasTest#liberarUnAnclajeQueYaNoEsInconsistenciaDevuelve409`; `InventarioEInconsistenciasTest#mandarAlAlmacenUnaBiciQueNoEstaPerdidaDevuelve409YNoLaMueve`

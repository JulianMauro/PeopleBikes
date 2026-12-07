# Matriz de trazabilidad (punto 42)

PeopleBikes · Grupo 3 · Entrega final 07/12/2026

Historia → criterio → caso → test → resultado. Cada criterio de las
[historias de usuario](historias-de-usuario.md) tiene sus [casos de prueba](casos-de-prueba.md) y al menos
un test automatizado. Cada test citado existe con ese nombre (se verificó con un script contra el código
de los tests) y corrió en las corridas finales del [informe de ejecución](informe-ejecucion.md).

## Resumen

| | Criterios | % |
|---|---|---|
| Con al menos un test automatizado | 76 de 76 | 100 % |
| Pasan | 76 | 100 % |
| Fallan | 0 | 0 % |

Dos criterios **Must** fallaban por defectos de la Parte A: D-27 (dos admins toman el mismo ticket a
la vez, HU-13.6) y D-28 (un pago inexistente respondía distinto que uno ajeno, HU-05.3). Se arreglaron
en esta entrega, cada uno en su commit y con un test que falla sin el arreglo; con eso se cumple el
criterio de salida "ningún criterio Must fallado" del [plan de pruebas](plan-de-pruebas.md).

HU-15.1 (Should) también fallaba, en el proceso que corre solo cada hora: D-30, que encontró
SonarQube. La parte "una sola vez" figuraba en esta matriz como sin test; el test que la cubre,
`VencimientoProgramadoTest`, falló antes del arreglo y pasa después.

## Cómo leer las columnas

- **Casos**: los casos de [casos-de-prueba.md](casos-de-prueba.md) que prueban el criterio.
- **Test(s) automatizado(s)**: `Clase#metodo` para el backend (JUnit); la ruta del spec y el título para
  Playwright; `SEC-nn` para `seguridad/tests-seguridad.mjs` (resultado en
  `seguridad/evidencias/final/resultados.txt`); `k6` para `carga/carga.js`; «nombre del pedido» para la
  colección de Postman (`postman/`, resultado en `postman/resultados/`); y los scripts de
  `docs/testing/evidencias/defectos/` para los defectos reproducidos por HTTP.
- **Nivel**: unitario = Mockito sin Spring; integración = `@SpringBootTest` con MockMvc y H2, MockMvc
  standalone, broker o servidor HTTP embebidos; E2E = Playwright contra la app levantada; seguridad =
  pedidos HTTP contra la app levantada; contrato = Newman contra la app levantada, con validación contra
  `/api/docs`; carga = k6.
- **Texto de la historia**: *Sí* = el escenario dice lo que hace la app. *Corregido* o *Precisado* = el
  texto se cambió en esta versión al cruzarlo con el código y los tests (ver abajo).
- **Resultado**: el de las corridas finales.

Los tests E2E (uno por archivo):

- `e2e/tests/01-registro-ingreso.spec.ts` · «una persona nueva se registra, cierra sesión y vuelve a ingresar a su inicio»
- `e2e/tests/02-contratar-plan.spec.ts` · «un cliente contrata un plan, lo paga y queda con la suscripción activa»
- `e2e/tests/03-sacar-devolver-bici.spec.ts` · «un cliente con plan activo desbloquea una bici y la devuelve en otra estación»
- `e2e/tests/04-ticket-soporte.spec.ts` · «un cliente reporta un problema y un admin, desde otra sesión, toma el ticket»
- `e2e/tests/05-admin-crea-estacion.spec.ts` · «desde el panel de administración, la estación nueva aparece en el listado»

## Matriz

| Criterio | Tipo | Casos | Test(s) automatizado(s) | Nivel | Texto de la historia | Resultado | Defecto |
|---|---|---|---|---|---|---|---|
| HU-01.1 | positivo | CP-001 | `e2e/tests/01-registro-ingreso.spec.ts` («una persona nueva se registra, cierra sesión y vuelve a ingresar a su inicio»); `UsuarioServiceTest#elRegistroPublicoSiempreCreaUnCliente`; Postman: «Registro (HU-01.1)» | E2E, unitario, contrato | Sí | Pasa | — |
| HU-01.2 | negativo | CP-002 | `UsuarioServiceTest#unEmailRepetidoDa409AunqueVengaConOtrasMayusculas`; Postman: «Registro con email repetido (HU-01.2)» | unitario, contrato | Sí | Pasa | — |
| HU-01.3 | negativo | CP-003, CP-004 | SEC-06 («Validación fallida (registro sin email)» → 400 `application/problem+json`); `ProblemDetailsTest#unJsonRotoDa400SinDetallesInternos`; Postman: «Registro con datos inválidos (HU-01.3)» | seguridad, integración, contrato | Sí. Ningún test mira que el `detail` nombre el campo | Pasa | D-02, D-18 |
| HU-01.4 | negativo | CP-005 | SEC-12 («Registro mandando rol SUPERADMIN, activo=false e id=1»); `AltaDeAdminsTest#elRegistroPublicoIgnoraElRolAdmin`; SEC-03 («Registro público mandando "rol":"ADMIN"»); Postman: «Registro mandando rol ADMIN (HU-01.4)» | seguridad, integración, contrato | Sí | Pasa | — |
| HU-02.1 | positivo | CP-006 | `e2e/tests/01-registro-ingreso.spec.ts` («una persona nueva se registra, cierra sesión y vuelve a ingresar a su inicio»); k6 (check `login 200`); SEC-01 («Control: token legítimo de A»); `AuthServiceTest#loginConCredencialesValidasDevuelveUnAccessYUnRefreshDelUsuario`; `AuthServiceTest#elEmailSeNormalizaAntesDeAutenticarYDeBuscarAlUsuario`; Postman: «Login (HU-02.1)» | E2E, carga, seguridad, unitario, contrato | Sí | Pasa | — |
| HU-02.2 | negativo | CP-007 | `HashesHeredadosTest#unUsuarioConOtraFuncionEntraYQuedaEnBcrypt` (401 con clave equivocada); `SeguridadEndurecimientoTest#bloqueaElLoginTrasCincoIntentosFallidos` (401 con email inexistente); `AuthServiceTest#unLoginFallidoDaSiempreElMismo401SinDecirPorQue`; Postman: «Login con contraseña incorrecta (HU-02.2)» | integración, unitario, contrato | Sí | Pasa | — |
| HU-02.3 | negativo | CP-008, CP-009 | `SeguridadEndurecimientoTest#bloqueaElLoginTrasCincoIntentosFallidos`; `SeguridadEndurecimientoTest#otraIpNoQuedaAfectadaPorElBloqueoAjeno`; SEC-02 | integración, seguridad | Sí | Pasa | — |
| HU-02.4 | negativo | CP-010, CP-011 | `ProblemDetailsTest#unTokenVencidoDa401`; `ProblemDetailsTest#unTokenDeOtroEmisorDa401AunqueLaFirmaSeaCorrecta`; SEC-01 (firma alterada, alg "none", otra clave); `AuthServiceTest#unRefreshInvalidoDa401SinTocarLaBase`; `AuthServiceTest#unAccessTokenNoSirveComoRefresh`; Postman: «Mis datos sin token (HU-02.4)» | integración, seguridad, unitario, contrato | Sí | Pasa | — |
| HU-02.5 | positivo | CP-012 | `e2e/tests/01-registro-ingreso.spec.ts` («una persona nueva se registra, cierra sesión y vuelve a ingresar a su inicio», paso "cierra sesión y vuelve al login") | E2E | Sí. El E2E no prueba entrar a una página privada después de salir. El cierre es del front: el JWT no se revoca y sirve hasta que vence | Pasa | — |
| HU-03.1 | positivo | CP-013 | SEC-11 («Control: el OPERADOR ve el inventario de flota») | seguridad | Sí. No hay test de backend con token de OPERADOR | Pasa | — |
| HU-03.2 | negativo | CP-014 | SEC-11 (OPERADOR, FINANZAS y AUDITOR contra pagos, cupones, flota, estaciones y usuarios); `AdminSeguridadTest#unAuditorConsultaPeroNoPuedeHacerAcciones` | seguridad, integración | Sí | Pasa | — |
| HU-03.3 | negativo | CP-015 | SEC-11 (cliente: reportes, CSV, pagos, cupones, auditoría, buscador, fichas, flota); `AdminSeguridadTest#unClienteRecibe403EnLasConsultasYEnLasAcciones`; `ReporteControllerTest#unClienteRecibe403`; Postman: «Un cliente no lista usuarios (HU-03.3)» | seguridad, integración, contrato | Sí | Pasa | — |
| HU-03.4 | negativo | CP-016, CP-017, CP-018 | `RolSuperadminTest#niUnAdminNiUnSuperadminCreanSuperadmins`; `RolSuperadminTest#unAdminNoSePuedeAsignarSuperadminEditando`; `AltaDeAdminsTest#unClienteNoPuedeCrearUsuarios` | integración | Sí | Pasa | D-21 (caso vecino: un ADMIN que le cambia el rol a un CLIENTE recibe 409) |
| HU-04.1 | positivo | CP-019, CP-020 | `SuscripcionUsuarioServiceTest#contratarSinNadaPendienteGeneraElPago`; `e2e/tests/02-contratar-plan.spec.ts` («un cliente contrata un plan, lo paga y queda con la suscripción activa»); Postman: «Contratar el plan (HU-04.1)» | unitario, E2E, contrato | Sí | Pasa | — |
| HU-04.2 | borde | CP-021 | `SuscripcionUsuarioServiceTest#contratarDeNuevoElMismoPlanDevuelveElPagoPendiente` | unitario | Sí | Pasa | — |
| HU-04.3 | negativo | CP-022 | `SuscripcionUsuarioServiceTest#conUnPagoDePlanPendienteNoSePuedeContratarOtroPlan` | unitario | Sí | Pasa | — |
| HU-04.4 | negativo | CP-023 | SEC-12 («Contratar mandando precio, monto, estado y usuarioId de más») | seguridad | Sí | Pasa | — |
| HU-05.1 | positivo | CP-024 | `e2e/tests/02-contratar-plan.spec.ts` («un cliente contrata un plan, lo paga y queda con la suscripción activa»); `PagoServiceTest#unPlanPagadoConOtroVigenteArrancaCuandoTerminaElVigente`; `MercadoPagoServiceTest#unPagoAprobadoPorElMontoCorrectoSeConfirma`; Postman: «Confirmar el pago (HU-05.1)» | E2E, unitario, contrato | Sí | Pasa | — |
| HU-05.2 | borde | CP-025 | `PagoServiceTest#confirmarDosVecesElMismoPagoDePlanCreaUnaSolaSuscripcion`; Postman: «Confirmar el mismo pago otra vez (HU-05.2)», «El plan se activó una sola vez (HU-05.2)» | unitario, contrato | Sí | Pasa | — |
| HU-05.3 | negativo | CP-026, CP-104 | `PagoServiceTest#nadieOperaSobreElPagoDeOtroSalvoUnAdmin`; `PagoServiceTest#aUnClienteUnPagoInexistenteLeRespondeLoMismoQueUnoAjeno`; `PagoServiceTest#aUnAdminUnPagoInexistenteLeDa404`; SEC-04 («A pide el pago de B», «A intenta rechazar el pago de B»); `MercadoPagoServiceTest#noSePagaUnPagoAjeno`; `docs/testing/evidencias/defectos/D-28-ids-de-pago-ajenos.sh` | unitario, seguridad | **Ampliado**: misma respuesta si el pago no existe | Pasa (fallaba en parte por D-28: el pago ajeno daba 403 y el inexistente 404) | D-28 |
| HU-05.4 | negativo | CP-027, CP-028 | `PagoServiceTest#unPagoRechazadoNoSePuedeConfirmar`; `PagoServiceTest#unPagoAnuladoNoSePuedeConfirmar`; `PagoServiceTest#unPagoReembolsadoNoVuelveAPagado` | unitario | Sí (por la confirmación manual; si lo aprueba Mercado Pago no hay 409: se ignora y queda en el log) | Pasa | — |
| HU-05.5 | negativo | CP-029 | `MercadoPagoServiceTest#siMercadoPagoNoRespondeElCheckoutDa503YElPagoSigueIntacto`; `MercadoPagoServiceTest#elTimeoutDelClienteEsDeCincoSegundos` | unitario | Sí | Pasa | D-03 |
| HU-05.6 | negativo | CP-030, CP-031 | `FirmaWebhookMercadoPagoTest#siCambiaElIdLaFirmaYaNoSirve`; `FirmaWebhookMercadoPagoTest#sinHeaderNoPasa`; `MercadoPagoServiceTest#unPagoAprobadoPorOtroMontoNoSeConfirma` | unitario | Sí. El 401 que devuelve `MercadoPagoController` con firma inválida no tiene test; sin secreto configurado la firma no se valida (el pago se vuelve a consultar en MP igual) | Pasa | — |
| HU-06.1 | positivo | CP-032 | `ViajeServiceTest#iniciarRetiraLaBiciLiberaElAnclajeYSumaUnUsuarioActivo`; `e2e/tests/03-sacar-devolver-bici.spec.ts` («un cliente con plan activo desbloquea una bici y la devuelve en otra estación»); k6 (check `iniciar viaje 201`); Postman: «Sacar la bici (HU-06.1)» | unitario, E2E, carga, contrato | Sí | Pasa | — |
| HU-06.2 | negativo | CP-033 | `ViajeServiceTest#sinPlanVigenteNoSeSacaUnaBici`; Postman: «Sacar bici sin plan vigente (HU-06.2)» | unitario, contrato | **Corregido**: decía 409; la app da 403 y el front depende de ese 403 (`UnlockForm.tsx`) | Pasa | — |
| HU-06.3 | borde | CP-034, CP-035 | `ViajeServiceTest#conCuatroViajesHoySePuedeSacarOtraYConCincoNo`; `ViajeServiceTest#hayQueEsperarLoQueDiceElPlanDesdeElUltimoViaje` | unitario | Sí (409 en los dos; el test mira el mensaje) | Pasa | — |
| HU-06.4 | negativo | CP-036 | `ViajeServiceTest#unaBiciQueNoEstaDisponibleNoSePuedeSacar`; `ViajeServiceTest#unCodigoDeBiciInexistenteDa404`; Postman: «Sacar una bici que no existe (HU-06.4)» | unitario, contrato | Sí (Postman mira el 404; el 409 de bici no disponible se mira por el mensaje) | Pasa | — |
| HU-06.5 | negativo | CP-037 | `ViajeServiceTest#conLaCuentaBloqueadaNoSeSacaUnaBici`; `ViajeServiceTest#conUnViajeEnCursoNoSeSacaOtraBici`; Postman: «Sacar otra con un viaje en curso (HU-06.5)» | unitario, contrato | **Corregido**: la cuenta bloqueada da 403, no 409 (Postman mira el 409 del viaje en curso) | Pasa | — |
| HU-07.1 | positivo | CP-038 | `ViajeServiceTest#finalizarDentroDelTiempoAnclaLaBiciSinStrike`; `e2e/tests/03-sacar-devolver-bici.spec.ts` («un cliente con plan activo desbloquea una bici y la devuelve en otra estación»); k6 (check `finalizar viaje 200`); Postman: «Devolver la bici (HU-07.1)» | unitario, E2E, carga, contrato | **Corregido**: el viaje no tiene estado FINALIZADO; se cierra con `fechaFin` y responde 200 | Pasa | — |
| HU-07.2 | borde | CP-039 | `ViajeServiceTest#finalizarFueraDeTiempoGeneraStrike`; `StrikeServiceTest#pasarseDelTiempoCobraSoloLosMinutosExtraYAvisa` | unitario | Sí | Pasa | — |
| HU-07.3 | negativo | CP-040 | `ViajeServiceTest#cerrarEnAnclajeOcupadoDevuelve409` | unitario | Sí | Pasa | — |
| HU-07.4 | negativo | CP-041 | `ViajeServiceTest#finalizarSinViajeEnCursoDevuelve409YNoTocaNada`; Postman: «Devolver sin viaje en curso (HU-07.4)» | unitario, contrato | Sí | Pasa | — |
| HU-07.5 | positivo | CP-042, CP-043 | `ResilienciaMensajeriaTest#unViajeFinalizadoLeLlegaALosDosSuscriptoresDelTopico` | integración | Sí | Pasa | — |
| HU-08.1 | borde | CP-044 | `StrikeServiceTest#alTercerStrikeActivoSeBloqueaLaCuentaYSeAvisa`; `StrikeServiceTest#unaCuentaYaBloqueadaNoSeBloqueaDosVeces` | unitario | Sí | Pasa | — |
| HU-08.2 | positivo | CP-045 | `PagoServiceTest#pagarElTiempoExtraSaldaElStrike` | unitario | **Corregido**: pagar salda la penalización pero no desbloquea la cuenta | Pasa | — |
| HU-08.3 | borde | CP-046 | `StrikeServiceTest#conDosStrikesActivosNoSeBloquea` | unitario | Sí (el test mira que no se bloquee, no que pueda sacar una bici) | Pasa | — |
| HU-08.4 | positivo | CP-047, CP-048, CP-049 | `SoporteServiceTest#acortarUnViajeHastaNoPasarseAnulaElStrike`; `SoporteServiceTest#anularUnStrikeAnulaSuCobroYDesbloqueaSiBajaDeTres`; `SoporteServiceTest#acortarUnViajeQueSigueExcedidoBajaElCobroPendiente` | unitario | **Corregido**: si el viaje acortado sigue excedido, el cobro baja en vez de anularse | Pasa | — |
| HU-09.1 | positivo | CP-050 | `e2e/tests/05-admin-crea-estacion.spec.ts` («desde el panel de administración, la estación nueva aparece en el listado»); `EstacionServiceTest#unaEstacionNuevaBuscaSusCoordenadasPorLaDireccion` | E2E, unitario | Sí | Pasa | D-14 |
| HU-09.2 | borde | CP-051 | `AnclajeServiceTest#seAgreganAnclajesHastaLlegarALaCapacidad`; `AnclajeServiceTest#noSeRepiteElNumeroDentroDeLaEstacion`; Postman: «Admin: anclaje 3 supera la capacidad (HU-09.2)» | unitario, contrato | Sí | Pasa | — |
| HU-09.3 | negativo | CP-052 | `AnclajeServiceTest#marcarFueraDeServicioUnAnclajeLibre`; `AnclajeServiceTest#marcarFueraDeServicioUnAnclajeOcupadoDevuelve409` | unitario | Sí | Pasa | — |
| HU-09.4 | negativo | CP-053, CP-054 | `EstacionServiceTest#siYaTraeCoordenadasNoLasBuscaYSiNoLasEncuentraSeCreaIgual`; `EstacionServiceTest#recalcularCoordenadasAvisaSiNoSePudo` | unitario | Sí. `GeocodingService` va mockeado: el timeout real (3 s de conexión, 5 s de lectura) y el `catch` de `RestClientException` no tienen test | Pasa | — |
| HU-09.5 | negativo | CP-055 | `IdempotenciaYETagTest#editarConUnETagViejoDa412YNoPisaElCambioAnterior` | integración | Sí | Pasa | — |
| HU-10.1 | positivo | CP-056 | `RegistroMunicipalClienteTest#unaRespuestaValidaSeTraduce` | integración | Sí | Pasa | — |
| HU-10.2 | negativo | CP-057 | `RegistroMunicipalClienteTest#elFaultDeNegocioDa422ConElMotivo` | integración | Sí | Pasa | — |
| HU-10.3 | negativo | CP-058, CP-059 | `RegistroMunicipalClienteTest#elFaultTecnicoDa502SinMostrarSuContenido`; `RegistroMunicipalClienteTest#siNoRespondeEnCincoSegundosDa503`; `RegistroMunicipalClienteTest#despuesDeTresFallosSeguidosDejaDeLlamar` | integración | Sí | Pasa | — |
| HU-10.4 | negativo | CP-060 | `RegistroMunicipalClienteTest#unaRespuestaConEntidadesExternasSeRechaza` | integración | **Precisado**: responde 502 | Pasa | — |
| HU-11.1 | positivo | CP-061, CP-062 | `BicicletaServiceTest#unaBiciNuevaEntraDesactivadaEnElAlmacen`; `BicicletaServiceTest#elAltaGuardaLaBiciQueArma`; Postman: «Admin: alta de bici (HU-11.1)» | unitario, contrato | **Corregido**: EN_ALMACEN no existe; la bici nueva queda DESACTIVADA | Pasa | D-24 (alta en almacén lleno) |
| HU-11.2 | negativo | CP-063 | `BicicletaServiceTest#crearConUnCodigoRepetidoDa409YNoGuarda`; Postman: «Admin: bici con código repetido (HU-11.2)» | unitario, contrato | Sí | Pasa | — |
| HU-11.3 | positivo | CP-064 | `TransicionesBicicletaTest#unaTransicionPermitidaCambiaElEstadoYLaBiciSigueEnElAlmacen`; `BicicletaServiceTest#unaBiciEnReparacionSinOrdenAbiertaSeDesactivaAMano` | integración, unitario | **Precisado**: qué transiciones y el 200 | Pasa | — |
| HU-11.4 | negativo | CP-065, CP-066 | `TransicionesBicicletaTest#unaTransicionInvalidaDa409YLaBiciNoCambia`; `BicicletaServiceTest#unaBiciConSuOrdenDeReparacionAbiertaNoSeDesactivaAMano`; `BicicletaServiceTest#unaBiciAncladaNoCambiaDeEstadoAMano` | integración, unitario | Sí | Pasa | D-16, D-23 |
| HU-12.1 | positivo | CP-067 | `MovimientoBicisServiceTest#deAlmacenAEstacionAnclaCadaBiciEnUnDockLibreDistinto`; `MovimientoBicisServiceTest#elMovimientoGuardaQuienLoHizoYDeDondeADonde`; Postman: «Admin: traslado del almacén a la estación (HU-12.1)» | unitario, contrato | Sí | Pasa | — |
| HU-12.2 | negativo | CP-068, CP-069 | `MovimientoBicisServiceTest#unaEstacionDestinoSinDocksLibresDevuelve409`; `MovimientoBicisServiceTest#unLoteMasGrandeQueLosDocksLibresFallaEnLaBiciQueNoEntra`; `MovimientoBicisServiceTest#unLoteQueNoEntraEnElAlmacenDestinoNoMueveNinguna` | unitario | Sí. Si el destino es una estación, el control es bici por bici y "no se mueve ninguna" lo garantiza el rollback de `@Transactional`; ningún test lo prueba contra una base | Pasa | D-24 |
| HU-12.3 | negativo | CP-070, CP-071 | `MovimientoBicisServiceTest#unaBiciQueEstaEnOtraEstacionDevuelve409YNoSeTocaSuDock`; `MovimientoBicisServiceTest#unaBiciQueEstaEnOtroAlmacenDevuelve409`; `MovimientoBicisServiceTest#unaBiciInexistenteDevuelve404ConSuId` | unitario | **Precisado**: 409, o 404 si la bici no existe | Pasa | D-22 (bici EN_REPARACION en el lote) |
| HU-13.1 | positivo | CP-072, CP-073 | `TicketServiceTest#crearPersisteElTicketYLoPublicaEnLaQueue`; `e2e/tests/04-ticket-soporte.spec.ts` («un cliente reporta un problema y un admin, desde otra sesión, toma el ticket») | unitario, E2E | Sí | Pasa | — |
| HU-13.2 | positivo | CP-074 | `TicketServiceTest#tomarAsignaElAdminYPasaAEnChat`; SEC-07; `e2e/tests/04-ticket-soporte.spec.ts` («un cliente reporta un problema y un admin, desde otra sesión, toma el ticket») | unitario, seguridad, E2E | Sí | Pasa | — |
| HU-13.3 | negativo | CP-075 | `TicketServiceTest#tomarUnTicketYaTomadoDevuelve409` | unitario | **Corregido el título**: el caso simultáneo pasó a HU-13.6 | Pasa | — |
| HU-13.4 | negativo | CP-076 | `ResilienciaMensajeriaTest#conElBrokerApagadoElTicketSeCreaYElAvisoLlegaCuandoVuelve` | integración | Sí | Pasa | D-01 |
| HU-13.5 | borde | CP-077, CP-078 | `IdempotenciaYETagTest#repetirElPedidoConLaMismaClaveCreaUnSoloTicketYDaLaMismaRespuesta` | integración | Sí | Pasa | — |
| HU-13.6 | borde | CP-103 | `TomarTicketConcurrenteTest#siDosAdminsLoTomanALaVezUnoRecibe200YElOtro409` (dos transacciones reales contra H2); `docs/testing/evidencias/defectos/D-27-dos-admins-toman-el-mismo-ticket.sh` (dos `PATCH /tomar` en paralelo, 25 veces) | integración, seguridad (HTTP contra la app) | **Nuevo**: separado de HU-13.3 | Pasa (antes del arreglo de D-27, los dos admins recibían 200 en 19 de 20 intentos) | D-27 |
| HU-14.1 | positivo | CP-079 | `SugerenciaServiceTest#devuelveElBorradorDeLaIA`; `SugerenciaEnVivoTest#respondeSoloSobreElServicio` (corre solo con `PROBAR_IA=si`) | unitario, integración | Sí. Que el borrador se pueda editar es del front y no tiene test | Pasa | — |
| HU-14.2 | negativo | CP-080 | `SugerenciaServiceTest#elTextoDelTicketNoSeMezclaConLasInstrucciones`; `SugerenciaServiceTest#unaRespuestaManipuladaOVaciaNoSeMuestra`; `SugerenciaServiceTest#fueraDeTemaAvisaAlAdminAunqueLaIAHayaEscritoAlgo` | unitario | Sí | Pasa | — |
| HU-14.3 | negativo | CP-081 | `SugerenciaServiceTest#unAdminNoPuedePedirSugerenciasDelTicketDeOtro`; `SugerenciaServiceTest#unTicketSinTomarNoTieneSugerencias` | unitario | **Precisado**: 403 si lo tomó otro admin, 409 si nadie lo tomó | Pasa | — |
| HU-14.4 | negativo | CP-082 | `SugerenciaServiceTest#conLaIACaidaElAdminPuedeSeguir`; `GatewayIATest#despuesDeTresFallosSeguidosNoLoLlamaMas`; `GatewayIATest#sinApiKeyNiLoIntenta` | unitario | **Precisado**: el aviso real y la pausa de 1 minuto | Pasa | — |
| HU-15.1 | positivo | CP-083 | `VencimientoSuscripcionServiceTest#unaSuscripcionVencidaPasaAVencidaYAvisaAlUsuario`; `VencimientoProgramadoTest#elJobGuardaElVencimientoYAvisaUnaSolaVez`; `VencimientoProgramadoTest#elJobGuardaQueYaAvisoQueElPlanEstaPorVencer` | unitario, integración | Sí | Pasa (fallaba por D-30: el proceso automático avisaba cada hora) | D-30 |
| HU-15.2 | positivo | CP-084, CP-085 | `NotificacionServiceTest#soloElDuenoLaMarcaComoLeida` | unitario | **Precisado**: la ajena da 403 | Pasa | — |
| HU-15.3 | negativo | CP-086 | `NotificacionServiceTest#unaInexistenteDa404` | unitario | Sí | Pasa | — |
| HU-16.1 | positivo | CP-087 | `ReporteControllerTest#unAdminVeElResumenConLaBaseVacia`; `ReporteControllerTest#cadaAreaResponde200ConLaBaseVaciaYUnClienteRecibe403`; SEC-11 («Control: el AUDITOR ve los reportes») | integración, seguridad | Sí | Pasa | D-10 |
| HU-16.2 | negativo | CP-088 | `RangoYAgrupadorTest#unRangoInvertidoEsUn400`; `RangoYAgrupadorTest#unRangoMasLargoQueElTopeEsUn400`; `ReporteControllerTest#unRangoInvalidoEsUn400ConMensaje` | unitario, integración | Sí | Pasa | D-10 |
| HU-16.3 | positivo | CP-089, CP-090 | `EscritorCsvTest#empiezaConBomUtf8ParaQueExcelEntiendaLasTildes`; `EscritorCsvTest#neutralizaLasFormulasPeroNoLosNumerosNegativos`; `ReporteControllerTest#elCsvSale_conBomYPuntoYComa_yConLaTablaPedida` | unitario, integración | **Precisado**: los negativos quedan como número | Pasa | D-10 |
| HU-16.4 | negativo | CP-091 | `ReporteControllerTest#unClienteRecibe403`; `ReporteControllerTest#unClienteNoExportaCsv`; SEC-11 («Cliente: exportar CSV de reportes») | integración, seguridad | Sí | Pasa | D-10 |
| HU-17.1 | positivo | CP-092 | `SuscripcionUsuarioServiceTest#conUnCuponElPagoNaceConElDescuentoYQuedaRegistradoElCanje`; `CuponTest#elPorcentajeDescuentaSobreElPrecio` | unitario | Sí | Pasa | — |
| HU-17.2 | borde | CP-093 | `CuponTest#elMontoFijoNuncaDescuentaMasQueElPrecio`; `SuscripcionUsuarioServiceTest#unCuponQueCubreTodoConfirmaElPagoEnElActo` | unitario | **Precisado**: el pago de $0 se confirma solo | Pasa | — |
| HU-17.3 | negativo | CP-094, CP-095 | `CuponServiceTest#laVentanaDeVigenciaDecideSiElCuponSirve`; `CuponServiceTest#unCodigoQueNoExisteDa404`; `SuscripcionUsuarioServiceTest#unCuponInvalidoNoGeneraPagoNiCanje` | unitario | **Corregido**: la contratación falla (409, o 404) y no se genera el pago | Pasa | — |
| HU-18.1 | positivo | CP-096, CP-097, CP-098 | `MantenimientoServiceTest#abrirParaUnaBiciEnEstacionLiberaElDockYLaLlevaAlTallerEnReparacion`; `MantenimientoServiceTest#cerrarDejaLaBiciDesactivadaEnElMismoAlmacenYGuardaResolucionYCosto`; `MovimientoBicisServiceTest#deAlmacenAEstacionAnclaCadaBiciEnUnDockLibreDistinto` | unitario | **Corregido**: al cerrar la orden queda DESACTIVADA en el almacén; DISPONIBLE recién con un traslado | Pasa | D-17, D-22, D-23 |
| HU-18.2 | positivo | CP-099, CP-100 | `RebalanceoTest#sugiereLlevarDeLaLlenaALaVaciaHastaDejarlasALaMitad`; `RebalanceoTest#primeroSeAtiendeLaEstacionQueMasNecesita`; `RebalanceoTest#aplicarReusaElTrasladoEnLoteYLoAudita` | unitario | Sí | Pasa | — |
| HU-18.3 | positivo | CP-101, CP-102 | `InventarioEInconsistenciasTest#detectaUnDockOcupadoSinBici`; `InventarioEInconsistenciasTest#detectaUnaBiciDisponibleSinAnclaje`; `InventarioEInconsistenciasTest#liberarUnAnclajeTrabadoLoDejaLibreYLoAudita` | unitario | **Corregido**: detecta anclaje OCUPADO sin bici, DISPONIBLE sin anclaje y EN_VIAJE sin viaje | Pasa | — |

## Cambios al texto de las historias en esta versión

Al cruzar cada criterio con su test y con el código aparecieron escenarios que no decían lo que la app
hace. En todos los casos la app estaba bien y se corrigió la historia:

- **Corregidos** (decían algo que la app no hace): HU-06.2 (sin plan da 403, no 409), HU-06.5 (cuenta
  bloqueada da 403), HU-07.1 (no existe el estado FINALIZADO), HU-08.2 (pagar no desbloquea), HU-08.4 (el
  cobro baja en vez de anularse si el viaje sigue excedido), HU-11.1 (no existe EN_ALMACEN), HU-17.3 (el
  cupón inválido hace fallar la contratación), HU-18.1 (al salir del taller la bici queda DESACTIVADA) y
  HU-18.3 (qué inconsistencias se detectan).
- **Precisados** (no estaban mal, pero no decían el código o el dato a mirar): HU-10.4, HU-11.3, HU-12.3,
  HU-14.3, HU-14.4, HU-15.2, HU-16.3 y HU-17.2.
- **Separado**: HU-13.3 decía "a la vez" en el título y describía un caso de uno después del otro. El caso
  secuencial quedó en HU-13.3 y el simultáneo pasó a HU-13.6, que fallaba (D-27, ya arreglado).
- **Ampliado**: HU-05.3 ahora pide la misma respuesta para un pago ajeno y uno inexistente, como ya hace
  la app con los usuarios. Fallaba en parte (D-28, ya arreglado).

## Partes de un criterio que ningún test verifica

Todos los criterios tienen un test. Lo que sigue son las partes que no, y dónde iría el test.

| Criterio | Parte sin test | Dónde iría |
|---|---|---|
| HU-01.3 | Que el `detail` del 400 nombre el campo inválido (Postman mira el 400 y el formato Problem Details) | `ProblemDetailsTest` |
| HU-02.5 | Que después de salir una página privada mande al login | `e2e/tests/01-registro-ingreso.spec.ts` (un paso más) |
| HU-03.1 | Acceso con token de OPERADOR en el backend (lo prueba SEC-11 contra la app levantada) | `AdminSeguridadTest` (ya crea un AUDITOR: lo mismo con un OPERADOR) |
| HU-05.6 | El 401 de `MercadoPagoController` con firma inválida y que no se confirme nada | Test MockMvc del webhook; hoy solo `FirmaWebhookMercadoPagoTest` (unitario) |
| HU-06.3, HU-06.5 | El código HTTP de la bici no disponible (409) y de la cuenta bloqueada (403): `ViajeServiceTest` mira el mensaje | `ViajeServiceTest` (agregar `getStatusCode()`) |
| HU-08.2 | Que pagar no levanta el bloqueo | `PagoServiceTest` |
| HU-08.3 | Que con 2 penalizaciones activas se pueda sacar una bici (hoy se prueba que no se bloquee) | `ViajeServiceTest` |
| HU-09.4 | Timeout real y error de red de `GeocodingService` | Test con `HttpServer` local, como `RegistroMunicipalClienteTest` |
| HU-12.2 | Que, si el destino es una estación, el lote quede sin mover ninguna bici cuando una no entra (rollback contra una base) | `@SpringBootTest` con H2, como `IdempotenciaYETagTest` |
| HU-14.1 | Que el borrador se pueda editar antes de mandarlo (front) | E2E con la IA simulada, o prueba manual |

## Observaciones

1. **Capacidad del almacén en otros caminos.** Abrir una orden de taller, cerrar un viaje en un almacén
   desde soporte y devolver una bici perdida desde Operación meten una bici en un almacén sin mirar su
   capacidad. Es a propósito (la bici tiene que quedar en algún lado) y está escrito en D-24.
2. **Bici sin ubicación que no se detecta.** Una bici DESACTIVADA o EN_REPARACION sin anclaje ni almacén
   no aparece en `inconsistencias()`. No se reprodujo una bici en ese estado, por eso no se registró
   como defecto; queda como mejora: si apareciera (por ejemplo, por una migración de datos), no se vería.
3. **Defectos sin escenario.** D-19 (un pago repetido en el buscador del panel), D-25 (500 con pedidos mal
   armados; quedó colgado de HU-01.3 en los casos, CP-004), D-26 (el contrato publicado no coincide con
   las respuestas) y D-29 (el mapa de calor del panel ensanchaba la página en pantallas chicas) no
   corresponden a un criterio de las historias.

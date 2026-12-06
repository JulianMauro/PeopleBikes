package com.mediconecta.modulos.soporte.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.almacen.entity.Almacen;
import com.mediconecta.modulos.almacen.repository.AlmacenRepository;
import com.mediconecta.modulos.chatP2P.service.ChatService;
import com.mediconecta.modulos.estacion.repository.AnclajeRepository;
import com.mediconecta.modulos.estacion.service.AnclajeService;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.notificacion.entity.TipoNotificacion;
import com.mediconecta.modulos.notificacion.service.NotificacionService;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.repository.PagoRepository;
import com.mediconecta.modulos.pago.service.PagoService;
import com.mediconecta.modulos.soporte.dto.CerrarViajeRequest;
import com.mediconecta.modulos.soporte.dto.ConfirmarPagoSoporteRequest;
import com.mediconecta.modulos.soporte.dto.CorregirViajeRequest;
import com.mediconecta.modulos.soporte.dto.ResultadoSoporteResponse;
import com.mediconecta.modulos.soporte.dto.ResumenUsuarioResponse;
import com.mediconecta.modulos.soporte.entity.AccionSoporte;
import com.mediconecta.modulos.soporte.entity.TipoAccionSoporte;
import com.mediconecta.modulos.soporte.repository.AccionSoporteRepository;
import com.mediconecta.modulos.strike.entity.EstadoStrike;
import com.mediconecta.modulos.strike.entity.Strike;
import com.mediconecta.modulos.strike.repository.StrikeRepository;
import com.mediconecta.modulos.tickets.entity.CategoriaTicket;
import com.mediconecta.modulos.tickets.entity.Ticket;
import com.mediconecta.modulos.tickets.repository.TicketRepository;
import com.mediconecta.modulos.usuario.entity.BloqueoCuenta;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.BloqueoCuentaRepository;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.modulos.viaje.entity.Viaje;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;
import com.mediconecta.modulos.viaje.service.ViajeService;
import com.mediconecta.testutil.Datos;

/**
 * Complementa a SoporteServiceTest con las ramas que ese no recorre: errores 404/403/409,
 * cerrar un viaje en un almacen, los distintos estados del strike al corregir un viaje,
 * el resumen completo del usuario y marcar un anclaje fuera de servicio.
 *
 * Plan de Datos.membresia(): 30 minutos incluidos y 10 pesos por minuto extra.
 */
@ExtendWith(MockitoExtension.class)
class SoporteServiceRamasTest {

	private static final long ADMIN = 99L;

	@Mock
	private TicketRepository ticketRepository;
	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private ViajeRepository viajeRepository;
	@Mock
	private ViajeService viajeService;
	@Mock
	private AlmacenRepository almacenRepository;
	@Mock
	private AnclajeRepository anclajeRepository;
	@Mock
	private AnclajeService anclajeService;
	@Mock
	private StrikeRepository strikeRepository;
	@Mock
	private PagoRepository pagoRepository;
	@Mock
	private PagoService pagoService;
	@Mock
	private SuscripcionUsuarioRepository suscripcionUsuarioRepository;
	@Mock
	private BloqueoCuentaRepository bloqueoCuentaRepository;
	@Mock
	private ChatService chatService;
	@Mock
	private NotificacionService notificacionService;
	@Mock
	private AccionSoporteRepository accionSoporteRepository;

	private SoporteService soporteService;
	private Usuario cliente;
	private Usuario admin;
	private Ticket ticket;

	@BeforeEach
	void setUp() {
		soporteService = new SoporteService(ticketRepository, usuarioRepository, viajeRepository, viajeService,
				almacenRepository, anclajeRepository, anclajeService, strikeRepository, pagoRepository, pagoService,
				suscripcionUsuarioRepository, bloqueoCuentaRepository, chatService, notificacionService,
				accionSoporteRepository);
		cliente = Datos.cliente(10L);
		admin = Datos.admin(ADMIN);
		ticket = Datos.conId(new Ticket(cliente, null, CategoriaTicket.OTRO, "ayuda"), 1L);
		ticket.tomar(admin);

		lenient().when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket));
		lenient().when(usuarioRepository.findById(ADMIN)).thenReturn(Optional.of(admin));
		lenient().when(accionSoporteRepository.save(any(AccionSoporte.class))).thenAnswer(inv -> inv.getArgument(0));
	}

	// ---------------------------------------------------------------- acceso

	@Test
	void unTicketInexistenteDevuelve404() {
		when(ticketRepository.findById(404L)).thenReturn(Optional.empty());

		assertStatus(() -> soporteService.resumen(ADMIN, 404L), HttpStatus.NOT_FOUND, "ticket no encontrado");
	}

	@Test
	void unTicketQueNadieTomoDevuelve403() {
		Ticket sinTomar = Datos.conId(new Ticket(cliente, null, CategoriaTicket.OTRO, "ayuda"), 2L);
		when(ticketRepository.findById(2L)).thenReturn(Optional.of(sinTomar));

		assertStatus(() -> soporteService.resumen(ADMIN, 2L), HttpStatus.FORBIDDEN, "solo el admin que tomo el ticket");
	}

	@Test
	void siElAdminAutenticadoYaNoExisteNoSeDesbloqueaNada() {
		BloqueoCuenta bloqueo = new BloqueoCuenta(cliente, "acumulo 3 strikes activos");
		when(bloqueoCuentaRepository.findByUsuarioIdAndActivoTrue(10L)).thenReturn(Optional.of(bloqueo));
		when(usuarioRepository.findById(ADMIN)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> soporteService.desbloquear(ADMIN, 1L, "motivo"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("usuario autenticado no encontrado");

		assertThat(bloqueo.isActivo()).isTrue();
	}

	// ---------------------------------------------------------------- resumen

	@Test
	void elResumenJuntaElPlanLosStrikesLosPagosYElViajeDelTicket() {
		Viaje enCurso = Datos.viajeEnCurso(7L, cliente, 10);
		Ticket conViaje = Datos.conId(new Ticket(cliente, enCurso, CategoriaTicket.ANCLAJE, "no traba"), 2L);
		conViaje.tomar(admin);
		Strike activo = strikeActivo(5L);
		Strike otroActivo = strikeActivo(8L);
		Strike anulado = strikeActivo(6L);
		anulado.anular();
		Instant vence = Instant.now().plus(Duration.ofDays(20));
		SuscripcionUsuario plan = Datos.conId(new SuscripcionUsuario(cliente, Datos.membresia(), Instant.now(), vence), 4L);
		when(ticketRepository.findById(2L)).thenReturn(Optional.of(conViaje));
		when(viajeRepository.findByUsuarioIdAndFechaFinIsNull(10L)).thenReturn(Optional.of(enCurso));
		when(suscripcionUsuarioRepository.findByUsuarioIdAndEstadoAndFechaFinAfter(eq(10L), eq(EstadoSuscripcion.ACTIVA),
				any())).thenReturn(Optional.of(plan));
		when(strikeRepository.findByUsuarioIdOrderByFechaGeneracionDesc(10L)).thenReturn(List.of(activo, anulado, otroActivo));
		when(pagoRepository.findByUsuarioIdAndEstado(10L, EstadoPago.PENDIENTE)).thenReturn(List.of(activo.getPago()));
		when(bloqueoCuentaRepository.findByUsuarioIdAndActivoTrue(10L))
				.thenReturn(Optional.of(new BloqueoCuenta(cliente, "acumulo 3 strikes activos")));

		ResumenUsuarioResponse resumen = soporteService.resumen(ADMIN, 2L);

		assertThat(resumen.ticketId()).isEqualTo(2L);
		assertThat(resumen.viajeDelTicketId()).isEqualTo(7L);
		assertThat(resumen.viajeEnCurso().id()).isEqualTo(7L);
		assertThat(resumen.plan()).isEqualTo(new ResumenUsuarioResponse.PlanVigente(4L, "Pase diario", 30, 5, vence));
		// Solo cuenta los ACTIVOS: el anulado aparece en la lista pero no suma para el bloqueo.
		assertThat(resumen.strikes()).hasSize(3);
		assertThat(resumen.strikesActivos()).isEqualTo(2);
		assertThat(resumen.strikesParaBloquear()).isEqualTo(3);
		assertThat(resumen.pagosPendientes()).singleElement().satisfies(p -> assertThat(p.id()).isEqualTo(5L));
		assertThat(resumen.bloqueo()).isNotNull();
	}

	@Test
	void unUsuarioSinNadaTieneElResumenVacio() {
		ResumenUsuarioResponse resumen = soporteService.resumen(ADMIN, 1L);

		assertThat(resumen.viajeDelTicketId()).isNull();
		assertThat(resumen.viajeEnCurso()).isNull();
		assertThat(resumen.plan()).isNull();
		assertThat(resumen.strikesActivos()).isZero();
		assertThat(resumen.bloqueo()).isNull();
		assertThat(resumen.ultimosViajes()).isEmpty();
		assertThat(resumen.acciones()).isEmpty();
	}

	// ---------------------------------------------------------------- cerrar viaje

	@Test
	void cerrarViajeEnAlmacenSinDecirEnQueEstadoQuedaLaBiciDevuelve400() {
		assertStatus(() -> soporteService.cerrarViaje(ADMIN, 1L, new CerrarViajeRequest(null, 3L, null, null, false, "m")),
				HttpStatus.BAD_REQUEST, "EN_REPARACION o DESACTIVADA");

		verify(viajeService, never()).enCursoParaCerrar(anyLong());
	}

	@Test
	void cerrarViajeEnUnAlmacenInexistenteDevuelve404() {
		Viaje viaje = Datos.viajeEnCurso(7L, cliente, 20);
		when(viajeService.enCursoParaCerrar(10L)).thenReturn(viaje);
		when(almacenRepository.findById(3L)).thenReturn(Optional.empty());

		assertStatus(() -> soporteService.cerrarViaje(ADMIN, 1L,
				new CerrarViajeRequest(null, 3L, EstadoBicicleta.EN_REPARACION, null, false, "m")),
				HttpStatus.NOT_FOUND, "almacen no encontrado");

		verify(viajeService, never()).cerrarEnAlmacen(any(), any(), any(), any(), eq(false));
	}

	@Test
	void cerrarViajeEnAlmacenConLaHoraRealDeLlegadaAvisaQueLaRetiraLogistica() {
		Viaje viaje = Datos.viajeEnCurso(7L, cliente, 60);
		Instant llegada = viaje.getFechaInicio().plus(Duration.ofMinutes(20));
		Almacen taller = Datos.almacen(3L);
		when(viajeService.enCursoParaCerrar(10L)).thenReturn(viaje);
		when(almacenRepository.findById(3L)).thenReturn(Optional.of(taller));
		doAnswer(inv -> {
			viaje.cerrar(null, inv.getArgument(3), inv.getArgument(4));
			return null;
		}).when(viajeService).cerrarEnAlmacen(viaje, taller, EstadoBicicleta.EN_REPARACION, llegada, false);

		ResultadoSoporteResponse resultado = soporteService.cerrarViaje(ADMIN, 1L,
				new CerrarViajeRequest(null, 3L, EstadoBicicleta.EN_REPARACION, llegada, false, "se le rompio la cadena"));

		// Se usa la hora que dio el admin (20 min), no "ahora" (60 min): no se paso del plan.
		assertThat(resultado.accion().tipo()).isEqualTo(TipoAccionSoporte.CERRAR_VIAJE);
		assertThat(resultado.accion().detalle())
				.contains("Cerré tu viaje #7", "la retira logística", "Duró 20 min (tu plan incluye 30).")
				.doesNotContain("Te pasaste");
		verify(notificacionService).crear(cliente, viaje, TipoNotificacion.SOPORTE, resultado.accion().detalle());
	}

	@Test
	void cerrarUnViajeExcedidoSinCondonarAvisaDelStrikeYDelCobro() {
		Viaje viaje = Datos.viajeEnCurso(7L, cliente, 60);
		Instant llegada = viaje.getFechaInicio().plus(Duration.ofMinutes(45));
		when(viajeService.enCursoParaCerrar(10L)).thenReturn(viaje);
		doAnswer(inv -> {
			viaje.cerrar(Datos.anclajeLibre(5L), inv.getArgument(2), inv.getArgument(3));
			return null;
		}).when(viajeService).cerrarEnAnclaje(viaje, 5L, llegada, false);

		ResultadoSoporteResponse resultado = soporteService.cerrarViaje(ADMIN, 1L,
				new CerrarViajeRequest(5L, null, null, llegada, false, "no le andaba la app"));

		// 45 min con 30 incluidos: 15 min de exceso a 10 pesos.
		assertThat(resultado.accion().detalle())
				.contains("Duró 45 min", "Te pasaste 15 min: se generó un strike y un cobro de $150.");
	}

	// ---------------------------------------------------------------- corregir viaje

	@Test
	void corregirUnViajeInexistenteDevuelve404() {
		when(viajeRepository.findParaModificar(7L)).thenReturn(Optional.empty());

		assertStatus(() -> soporteService.corregirViaje(ADMIN, 1L, 7L, new CorregirViajeRequest(Instant.now(), "m")),
				HttpStatus.NOT_FOUND, "viaje no encontrado");
	}

	@Test
	void corregirUnViajeEnCursoDevuelve409() {
		Viaje enCurso = Datos.viajeEnCurso(7L, cliente, 45);
		when(viajeRepository.findParaModificar(7L)).thenReturn(Optional.of(enCurso));

		assertStatus(() -> soporteService.corregirViaje(ADMIN, 1L, 7L, new CorregirViajeRequest(Instant.now(), "m")),
				HttpStatus.CONFLICT, "sigue en curso");

		assertThat(enCurso.getFechaFin()).isNull();
	}

	/** La nueva hora tiene que quedar entre el inicio y el fin actual: -1 = antes del inicio, 45 = igual al fin. */
	@ParameterizedTest(name = "nuevo fin a {0} min del inicio")
	@ValueSource(longs = { -1, 45, 50 })
	void corregirFueraDelRangoDelViajeDevuelve400(long minutosDesdeElInicio) {
		Viaje viaje = viajeCerrado(45);
		Instant finOriginal = viaje.getFechaFin();
		when(viajeRepository.findParaModificar(7L)).thenReturn(Optional.of(viaje));

		assertStatus(() -> soporteService.corregirViaje(ADMIN, 1L, 7L, new CorregirViajeRequest(
				viaje.getFechaInicio().plus(Duration.ofMinutes(minutosDesdeElInicio)), "m")),
				HttpStatus.BAD_REQUEST, "entre el inicio del viaje y su hora de fin actual");

		assertThat(viaje.getFechaFin()).isEqualTo(finOriginal);
	}

	@Test
	void corregirElViajeDeOtroUsuarioDevuelve403() {
		Viaje ajeno = Datos.viajeEnCurso(7L, Datos.cliente(77L), 45);
		ajeno.cerrar(Datos.anclajeLibre(5L), ajeno.getFechaInicio().plus(Duration.ofMinutes(45)), false);
		Instant finOriginal = ajeno.getFechaFin();
		when(viajeRepository.findParaModificar(7L)).thenReturn(Optional.of(ajeno));

		assertStatus(() -> soporteService.corregirViaje(ADMIN, 1L, 7L,
				new CorregirViajeRequest(ajeno.getFechaInicio().plus(Duration.ofMinutes(10)), "m")),
				HttpStatus.FORBIDDEN, "el viaje no es del usuario de este ticket");

		assertThat(ajeno.getFechaFin()).isEqualTo(finOriginal);
	}

	@Test
	void corregirUnViajeSinStrikeSoloCambiaLaDuracion() {
		Viaje viaje = viajeCerrado(25);
		when(viajeRepository.findParaModificar(7L)).thenReturn(Optional.of(viaje));
		when(strikeRepository.findByViajeId(7L)).thenReturn(Optional.empty());

		ResultadoSoporteResponse resultado = soporteService.corregirViaje(ADMIN, 1L, 7L,
				new CorregirViajeRequest(viaje.getFechaInicio().plus(Duration.ofMinutes(15)), "llego antes"));

		assertThat(viaje.duracionMinutos()).isEqualTo(15);
		assertThat(resultado.accion().tipo()).isEqualTo(TipoAccionSoporte.CORREGIR_VIAJE);
		assertThat(resultado.accion().detalle()).isEqualTo("Corregí tu viaje #7: ahora dura 15 min (tu plan incluye 30).");
	}

	@Test
	void corregirUnViajeConElStrikeYaPagadoAvisaQueNoHayReintegro() {
		Viaje viaje = viajeCerrado(45);
		Strike saldado = strikeDe(viaje);
		saldado.saldar();
		saldado.getPago().confirmar("MP-1");
		when(viajeRepository.findParaModificar(7L)).thenReturn(Optional.of(viaje));
		when(strikeRepository.findByViajeId(7L)).thenReturn(Optional.of(saldado));

		ResultadoSoporteResponse resultado = soporteService.corregirViaje(ADMIN, 1L, 7L,
				new CorregirViajeRequest(viaje.getFechaInicio().plus(Duration.ofMinutes(20)), "llego antes"));

		assertThat(saldado.getEstado()).isEqualTo(EstadoStrike.SALDADO);
		assertThat(saldado.getPago().getEstado()).isEqualTo(EstadoPago.PAGADO);
		assertThat(resultado.accion().detalle()).contains("ya estaba pagado: no hay reintegro");
	}

	@Test
	void corregirUnViajeConElStrikeYaAnuladoNoLoVuelveATocar() {
		Viaje viaje = viajeCerrado(45);
		Strike anulado = strikeDe(viaje);
		anulado.anular();
		when(viajeRepository.findParaModificar(7L)).thenReturn(Optional.of(viaje));
		when(strikeRepository.findByViajeId(7L)).thenReturn(Optional.of(anulado));

		ResultadoSoporteResponse resultado = soporteService.corregirViaje(ADMIN, 1L, 7L,
				new CorregirViajeRequest(viaje.getFechaInicio().plus(Duration.ofMinutes(40)), "llego antes"));

		assertThat(anulado.getPago().getMonto()).isEqualByComparingTo("150");
		assertThat(resultado.accion().detalle()).doesNotContain("strike", "cobro");
	}

	@Test
	void corregirHastaNoPasarseDesbloqueaLaCuentaSiBajaDelUmbral() {
		Viaje viaje = viajeCerrado(45);
		Strike strike = strikeDe(viaje);
		BloqueoCuenta bloqueo = new BloqueoCuenta(cliente, "acumulo 3 strikes activos");
		when(viajeRepository.findParaModificar(7L)).thenReturn(Optional.of(viaje));
		when(strikeRepository.findByViajeId(7L)).thenReturn(Optional.of(strike));
		when(strikeRepository.findByUsuarioIdAndEstado(10L, EstadoStrike.ACTIVO))
				.thenReturn(List.of(strikeActivo(6L), strikeActivo(8L)));
		when(bloqueoCuentaRepository.findByUsuarioIdAndActivoTrue(10L)).thenReturn(Optional.of(bloqueo));

		ResultadoSoporteResponse resultado = soporteService.corregirViaje(ADMIN, 1L, 7L,
				new CorregirViajeRequest(viaje.getFechaInicio().plus(Duration.ofMinutes(30)), "llego antes"));

		// 30 min justos con 30 incluidos: ya no se paso.
		assertThat(viaje.isExcedioTiempo()).isFalse();
		assertThat(strike.getEstado()).isEqualTo(EstadoStrike.ANULADO);
		assertThat(bloqueo.isActivo()).isFalse();
		assertThat(resultado.accion().detalle()).contains("anulé el strike", "Tu cuenta quedó desbloqueada.");
	}

	@Test
	void corregirUnViajeQueSigueExcedidoConUnStrikeSinCobroNoAjustaNada() {
		Viaje viaje = viajeCerrado(45);
		Strike sinCobro = Datos.conId(new Strike(cliente, viaje), 5L);
		when(viajeRepository.findParaModificar(7L)).thenReturn(Optional.of(viaje));
		when(strikeRepository.findByViajeId(7L)).thenReturn(Optional.of(sinCobro));

		ResultadoSoporteResponse resultado = soporteService.corregirViaje(ADMIN, 1L, 7L,
				new CorregirViajeRequest(viaje.getFechaInicio().plus(Duration.ofMinutes(40)), "llego antes"));

		assertThat(sinCobro.getEstado()).isEqualTo(EstadoStrike.ACTIVO);
		assertThat(resultado.accion().detalle()).doesNotContain("bajó");
	}

	/** Un cobro ya rechazado no se puede ajustar (Pago.ajustarMonto tiraria IllegalStateException). */
	@Test
	void corregirUnViajeQueSigueExcedidoConElCobroRechazadoNoLoAjusta() {
		Viaje viaje = viajeCerrado(45);
		Strike strike = strikeDe(viaje);
		strike.getPago().rechazar();
		when(viajeRepository.findParaModificar(7L)).thenReturn(Optional.of(viaje));
		when(strikeRepository.findByViajeId(7L)).thenReturn(Optional.of(strike));

		ResultadoSoporteResponse resultado = soporteService.corregirViaje(ADMIN, 1L, 7L,
				new CorregirViajeRequest(viaje.getFechaInicio().plus(Duration.ofMinutes(40)), "llego antes"));

		assertThat(strike.getPago().getMonto()).isEqualByComparingTo("150");
		assertThat(resultado.accion().detalle()).doesNotContain("bajó");
	}

	// ---------------------------------------------------------------- anular strike

	@Test
	void anularUnStrikeInexistenteDevuelve404() {
		when(strikeRepository.findParaModificar(5L)).thenReturn(Optional.empty());

		assertStatus(() -> soporteService.anularStrike(ADMIN, 1L, 5L, "m"), HttpStatus.NOT_FOUND, "strike no encontrado");
	}

	@Test
	void anularUnStrikeYaAnuladoDevuelve409() {
		Strike anulado = strikeActivo(5L);
		anulado.anular();
		when(strikeRepository.findParaModificar(5L)).thenReturn(Optional.of(anulado));

		assertStatus(() -> soporteService.anularStrike(ADMIN, 1L, 5L, "m"), HttpStatus.CONFLICT, "ya estaba anulado");

		verify(accionSoporteRepository, never()).save(any());
	}

	@Test
	void anularUnStrikeSinCobroNoMencionaNingunCobro() {
		Strike sinCobro = Datos.conId(new Strike(cliente, Datos.viajeEnCurso(5L, cliente, 45)), 5L);
		when(strikeRepository.findParaModificar(5L)).thenReturn(Optional.of(sinCobro));

		ResultadoSoporteResponse resultado = soporteService.anularStrike(ADMIN, 1L, 5L, "fallo del anclaje");

		assertThat(sinCobro.getEstado()).isEqualTo(EstadoStrike.ANULADO);
		// Sin bloqueo activo no hay nada que desbloquear.
		assertThat(resultado.accion().detalle()).isEqualTo("Anulé el strike del viaje #5.");
		assertThat(resultado.accion().tipo()).isEqualTo(TipoAccionSoporte.ANULAR_STRIKE);
	}

	/** Limite del umbral: si despues de anular quedan justo 3 activos, la cuenta sigue bloqueada. */
	@Test
	void anularUnStrikeYQuedarConTresActivosNoLevantaElBloqueo() {
		Strike strike = strikeActivo(5L);
		BloqueoCuenta bloqueo = new BloqueoCuenta(cliente, "acumulo 3 strikes activos");
		when(strikeRepository.findParaModificar(5L)).thenReturn(Optional.of(strike));
		when(strikeRepository.findByUsuarioIdAndEstado(10L, EstadoStrike.ACTIVO))
				.thenReturn(List.of(strikeActivo(6L), strikeActivo(8L), strikeActivo(9L)));
		when(bloqueoCuentaRepository.findByUsuarioIdAndActivoTrue(10L)).thenReturn(Optional.of(bloqueo));

		ResultadoSoporteResponse resultado = soporteService.anularStrike(ADMIN, 1L, 5L, "m");

		assertThat(strike.getEstado()).isEqualTo(EstadoStrike.ANULADO);
		assertThat(bloqueo.isActivo()).isTrue();
		assertThat(resultado.accion().detalle()).doesNotContain("desbloqueada");
	}

	@Test
	void anularUnStrikeConElCobroYaPagadoNoAnulaElPago() {
		Strike strike = strikeActivo(5L);
		strike.getPago().confirmar("MP-1");
		when(strikeRepository.findParaModificar(5L)).thenReturn(Optional.of(strike));

		soporteService.anularStrike(ADMIN, 1L, 5L, "m");

		assertThat(strike.getEstado()).isEqualTo(EstadoStrike.ANULADO);
		assertThat(strike.getPago().getEstado()).isEqualTo(EstadoPago.PAGADO);
	}

	// ---------------------------------------------------------------- confirmar pago

	@Test
	void confirmarUnPagoInexistenteDevuelve404() {
		when(pagoRepository.findById(3L)).thenReturn(Optional.empty());

		assertStatus(() -> soporteService.confirmarPago(ADMIN, 1L, 3L, new ConfirmarPagoSoporteRequest("REF", "m")),
				HttpStatus.NOT_FOUND, "pago no encontrado");
	}

	@Test
	void confirmarElPagoDeOtroUsuarioDevuelve403() {
		Pago ajeno = Datos.conId(new Pago(Datos.cliente(77L), null, null, ConceptoPago.TIEMPO_EXTRA, BigDecimal.TEN), 3L);
		when(pagoRepository.findById(3L)).thenReturn(Optional.of(ajeno));

		assertStatus(() -> soporteService.confirmarPago(ADMIN, 1L, 3L, new ConfirmarPagoSoporteRequest("REF", "m")),
				HttpStatus.FORBIDDEN, "el pago no es del usuario de este ticket");

		verify(pagoService, never()).confirmar(any(), anyLong(), any());
	}

	@Test
	void confirmarUnPlanSinOtroVigenteLoActiva() {
		Pago plan = Datos.conId(new Pago(cliente, null, Datos.membresia(), ConceptoPago.MEMBRESIA, new BigDecimal("1000")), 3L);
		when(pagoRepository.findById(3L)).thenReturn(Optional.of(plan));
		when(suscripcionUsuarioRepository.findByUsuarioIdAndEstadoAndFechaFinAfter(eq(10L), eq(EstadoSuscripcion.ACTIVA),
				any())).thenReturn(Optional.empty());

		ResultadoSoporteResponse resultado = soporteService.confirmarPago(ADMIN, 1L, 3L,
				new ConfirmarPagoSoporteRequest("MP-9", "pago en efectivo"));

		verify(pagoService).confirmar(admin, 3L, "MP-9");
		assertThat(resultado.accion().tipo()).isEqualTo(TipoAccionSoporte.CONFIRMAR_PAGO);
		assertThat(resultado.accion().detalle()).isEqualTo("Confirmé tu pago de $1000 del plan Pase diario: ya lo tenés activo.");
	}

	// ---------------------------------------------------------------- desbloquear

	/** Limite: con 2 strikes activos (uno menos que el umbral de 3) no hace falta advertir nada. */
	@Test
	void desbloquearConMenosStrikesQueElUmbralNoAdvierteNada() {
		BloqueoCuenta bloqueo = new BloqueoCuenta(cliente, "acumulo 3 strikes activos");
		when(bloqueoCuentaRepository.findByUsuarioIdAndActivoTrue(10L)).thenReturn(Optional.of(bloqueo));
		when(strikeRepository.findByUsuarioIdAndEstado(10L, EstadoStrike.ACTIVO))
				.thenReturn(List.of(strikeActivo(6L), strikeActivo(8L)));

		ResultadoSoporteResponse resultado = soporteService.desbloquear(ADMIN, 1L, "pago todo");

		assertThat(bloqueo.isActivo()).isFalse();
		assertThat(resultado.accion().tipo()).isEqualTo(TipoAccionSoporte.DESBLOQUEAR_CUENTA);
		assertThat(resultado.accion().detalle()).isEqualTo("Desbloqueé tu cuenta: ya podés volver a sacar bicis.");
		verify(notificacionService).crear(eq(cliente), isNull(), eq(TipoNotificacion.SOPORTE), any());
	}

	// ---------------------------------------------------------------- anclaje fuera de servicio

	@Test
	void marcarUnAnclajeFueraDeServicioLoDelegaYAvisaAlUsuario() {
		when(anclajeRepository.findById(5L)).thenReturn(Optional.of(Datos.anclajeLibre(5L)));

		ResultadoSoporteResponse resultado = soporteService.anclajeFueraDeServicio(ADMIN, 1L, 5L, "no traba");

		verify(anclajeService).marcarFueraServicio(5L);
		assertThat(resultado.accion().tipo()).isEqualTo(TipoAccionSoporte.ANCLAJE_FUERA_SERVICIO);
		assertThat(resultado.accion().detalle()).startsWith("Marqué fuera de servicio Plaza de Mayo, anclaje 5:");
		assertThat(resultado.accion().motivo()).isEqualTo("no traba");
	}

	@Test
	void siElAnclajeNoSePuedeMarcarNoSeRegistraNiSeAvisa() {
		when(anclajeService.marcarFueraServicio(5L))
				.thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "el anclaje esta ocupado por una bicicleta"));

		assertStatus(() -> soporteService.anclajeFueraDeServicio(ADMIN, 1L, 5L, "no traba"), HttpStatus.CONFLICT,
				"ocupado");

		verify(accionSoporteRepository, never()).save(any());
		verify(chatService, never()).enviar(anyLong(), anyLong(), any());
		verify(notificacionService, never()).crear(any(), any(), any(), any());
	}

	// ---------------------------------------------------------------- helpers

	/** Strike ACTIVO del cliente con su cobro PENDIENTE de 150. */
	private Strike strikeActivo(long id) {
		Viaje viaje = Datos.viajeEnCurso(id, cliente, 45);
		Strike strike = Datos.conId(new Strike(cliente, viaje), id);
		strike.asociarPago(Datos.conId(new Pago(cliente, viaje, null, ConceptoPago.TIEMPO_EXTRA, new BigDecimal("150")), id));
		return strike;
	}

	private Viaje viajeCerrado(long minutos) {
		Viaje viaje = Datos.viajeEnCurso(7L, cliente, minutos);
		viaje.cerrar(Datos.anclajeLibre(5L), viaje.getFechaInicio().plus(Duration.ofMinutes(minutos)), false);
		return viaje;
	}

	private Strike strikeDe(Viaje viaje) {
		Strike strike = Datos.conId(new Strike(cliente, viaje), 5L);
		strike.asociarPago(Datos.conId(new Pago(cliente, viaje, null, ConceptoPago.TIEMPO_EXTRA, new BigDecimal("150")), 5L));
		return strike;
	}

	private static void assertStatus(ThrowingCallable accion, HttpStatus status, String mensaje) {
		assertThatThrownBy(accion)
				.isInstanceOfSatisfying(ResponseStatusException.class,
						e -> assertThat(e.getStatusCode()).isEqualTo(status))
				.hasMessageContaining(mensaje);
	}
}

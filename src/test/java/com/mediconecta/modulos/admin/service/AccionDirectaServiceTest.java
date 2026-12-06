package com.mediconecta.modulos.admin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.almacen.entity.Almacen;
import com.mediconecta.modulos.almacen.repository.AlmacenRepository;
import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.estacion.entity.Anclaje;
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
import com.mediconecta.modulos.strike.entity.EstadoStrike;
import com.mediconecta.modulos.strike.entity.Strike;
import com.mediconecta.modulos.strike.repository.StrikeRepository;
import com.mediconecta.modulos.usuario.entity.BloqueoCuenta;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.BloqueoCuentaRepository;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.modulos.viaje.entity.Viaje;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;
import com.mediconecta.modulos.viaje.service.ViajeService;
import com.mediconecta.testutil.Datos;

/**
 * Acciones directas del panel (sin ticket): mismas reglas que soporte, pero el rastro es la
 * auditoria con el motivo y un aviso al usuario. Unit test puro: todo lo que no es el service
 * es un mock, y las entidades son las reales (sus cambios de estado son parte de lo que se prueba).
 */
@ExtendWith(MockitoExtension.class)
class AccionDirectaServiceTest {

	@Mock
	private ViajeRepository viajeRepository;
	@Mock
	private ViajeService viajeService;
	@Mock
	private AlmacenRepository almacenRepository;
	@Mock
	private StrikeRepository strikeRepository;
	@Mock
	private BloqueoCuentaRepository bloqueoCuentaRepository;
	@Mock
	private PagoRepository pagoRepository;
	@Mock
	private PagoService pagoService;
	@Mock
	private SuscripcionUsuarioRepository suscripcionUsuarioRepository;
	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private AnclajeService anclajeService;
	@Mock
	private AnclajeRepository anclajeRepository;
	@Mock
	private NotificacionService notificacionService;
	@Mock
	private AuditoriaService auditoriaService;

	private AccionDirectaService service;
	private Usuario cliente;
	private Usuario admin;

	@BeforeEach
	void setUp() {
		service = new AccionDirectaService(viajeRepository, viajeService, almacenRepository, strikeRepository,
				bloqueoCuentaRepository, pagoRepository, pagoService, suscripcionUsuarioRepository, usuarioRepository,
				anclajeService, anclajeRepository, notificacionService, auditoriaService);
		cliente = Datos.cliente(10L);
		admin = Datos.admin(99L);
		lenient().when(usuarioRepository.findById(99L)).thenReturn(Optional.of(admin));
	}

	// ------------------------------------------------------------------ cerrar viaje

	@ParameterizedTest(name = "anclaje={0}, almacen={1}")
	@CsvSource(value = { "NULL, NULL", "5, 3" }, nullValues = "NULL")
	void cerrarViajeExigeUnAnclajeOUnAlmacenNoAmbosNiNinguno(Long anclajeId, Long almacenId) {
		CerrarViajeRequest request = new CerrarViajeRequest(anclajeId, almacenId, EstadoBicicleta.EN_REPARACION, null,
				false, "motivo");

		assertStatus(() -> service.cerrarViaje(99L, 7L, request), HttpStatus.BAD_REQUEST, "un anclaje o un almacen");
		verifyNoInteractions(viajeRepository, viajeService, auditoriaService, notificacionService);
	}

	@Test
	void cerrarViajeEnAlmacenSinEstadoDeLaBiciDevuelve400() {
		CerrarViajeRequest request = new CerrarViajeRequest(null, 3L, null, null, false, "motivo");

		assertStatus(() -> service.cerrarViaje(99L, 7L, request), HttpStatus.BAD_REQUEST, "EN_REPARACION o DESACTIVADA");
		verifyNoInteractions(viajeRepository, viajeService, auditoriaService);
	}

	@Test
	void cerrarUnViajeInexistenteDevuelve404() {
		when(viajeRepository.findParaModificar(7L)).thenReturn(Optional.empty());

		assertStatus(() -> service.cerrarViaje(99L, 7L, enAnclaje(5L, null, false)), HttpStatus.NOT_FOUND,
				"viaje no encontrado");
		verifyNoInteractions(viajeService, auditoriaService, notificacionService);
	}

	@Test
	void cerrarUnViajeYaCerradoDevuelve409YNoLoTocaDeNuevo() {
		Viaje viaje = Datos.viajeEnCurso(7L, cliente, 20);
		viaje.cerrar(Datos.anclajeLibre(5L), Instant.now(), false);
		when(viajeRepository.findParaModificar(7L)).thenReturn(Optional.of(viaje));

		assertStatus(() -> service.cerrarViaje(99L, 7L, enAnclaje(6L, null, false)), HttpStatus.CONFLICT,
				"ya estaba cerrado");
		verifyNoInteractions(viajeService, auditoriaService, notificacionService);
	}

	@Test
	void cerrarViajeEnAnclajeDelegaEnViajeServiceAuditaYAvisaAlUsuario() {
		Viaje viaje = Datos.viajeEnCurso(7L, cliente, 45);
		Instant fin = viaje.getFechaInicio().plus(Duration.ofMinutes(45));
		when(viajeRepository.findParaModificar(7L)).thenReturn(Optional.of(viaje));
		// ViajeService es un mock: el cierre real lo simulamos para que la duracion quede fija.
		doAnswer(inv -> {
			viaje.cerrar(Datos.anclajeLibre(5L), inv.getArgument(2), inv.getArgument(3));
			return null;
		}).when(viajeService).cerrarEnAnclaje(eq(viaje), eq(5L), eq(fin), eq(true));

		String detalle = service.cerrarViaje(99L, 7L, enAnclaje(5L, fin, true));

		assertThat(detalle).isEqualTo(
				"Viaje #7 de juana10@ejemplo.com cerrado a mano: la bici PB-001 quedó anclada (45 min)");
		verify(viajeService).cerrarEnAnclaje(viaje, 5L, fin, true);
		verify(viajeService, never()).cerrarEnAlmacen(any(), any(), any(), any(), anyBoolean());
		verify(auditoriaService).registrar(99L, "CERRAR_VIAJE", "VIAJE", 7L, detalle, "el dock no trababa");
		verify(notificacionService).crear(eq(cliente), eq(viaje), eq(TipoNotificacion.SOPORTE),
				argThat(m -> m.startsWith("Cerramos tu viaje #7: la bici PB-001 quedó anclada")
						&& m.endsWith("Motivo: el dock no trababa")));
	}

	@Test
	void cerrarViajeSinHoraDeFinUsaLaHoraActual() {
		Viaje viaje = Datos.viajeEnCurso(7L, cliente, 10);
		when(viajeRepository.findParaModificar(7L)).thenReturn(Optional.of(viaje));
		Instant antes = Instant.now();

		service.cerrarViaje(99L, 7L, enAnclaje(5L, null, false));

		ArgumentCaptor<Instant> fin = ArgumentCaptor.forClass(Instant.class);
		verify(viajeService).cerrarEnAnclaje(eq(viaje), eq(5L), fin.capture(), eq(false));
		assertThat(fin.getValue()).isBetween(antes, Instant.now());
	}

	@Test
	void cerrarViajeEnAlmacenMandaLaBiciAlAlmacenConElEstadoPedido() {
		Viaje viaje = Datos.viajeEnCurso(7L, cliente, 10);
		Almacen almacen = Datos.almacen(3L);
		Instant fin = Instant.now();
		when(viajeRepository.findParaModificar(7L)).thenReturn(Optional.of(viaje));
		when(almacenRepository.findById(3L)).thenReturn(Optional.of(almacen));

		String detalle = service.cerrarViaje(99L, 7L,
				new CerrarViajeRequest(null, 3L, EstadoBicicleta.DESACTIVADA, fin, false, "se rompio la cadena"));

		verify(viajeService).cerrarEnAlmacen(viaje, almacen, EstadoBicicleta.DESACTIVADA, fin, false);
		verify(viajeService, never()).cerrarEnAnclaje(any(), anyLong(), any(), anyBoolean());
		assertThat(detalle).startsWith("Viaje #7 de juana10@ejemplo.com cerrado a mano: la bici PB-001 fue al almacén Deposito");
		verify(auditoriaService).registrar(99L, "CERRAR_VIAJE", "VIAJE", 7L, detalle, "se rompio la cadena");
	}

	@Test
	void cerrarViajeEnUnAlmacenInexistenteDevuelve404SinCerrarNada() {
		Viaje viaje = Datos.viajeEnCurso(7L, cliente, 10);
		when(viajeRepository.findParaModificar(7L)).thenReturn(Optional.of(viaje));
		when(almacenRepository.findById(3L)).thenReturn(Optional.empty());

		assertStatus(() -> service.cerrarViaje(99L, 7L,
				new CerrarViajeRequest(null, 3L, EstadoBicicleta.EN_REPARACION, null, false, "motivo")),
				HttpStatus.NOT_FOUND, "almacen no encontrado");
		verifyNoInteractions(viajeService, auditoriaService, notificacionService);
		assertThat(viaje.getFechaFin()).isNull();
	}

	// ------------------------------------------------------------------ anular strike

	@Test
	void anularUnStrikeInexistenteDevuelve404() {
		when(strikeRepository.findParaModificar(5L)).thenReturn(Optional.empty());

		assertStatus(() -> service.anularStrike(99L, 5L, "motivo"), HttpStatus.NOT_FOUND, "strike no encontrado");
		verifyNoInteractions(auditoriaService);
	}

	@Test
	void unStrikeSaldadoNoSeAnulaPorqueNoHayReintegros() {
		Strike strike = strikeActivo(5L);
		strike.saldar();
		when(strikeRepository.findParaModificar(5L)).thenReturn(Optional.of(strike));

		assertStatus(() -> service.anularStrike(99L, 5L, "motivo"), HttpStatus.CONFLICT, "no hay reintegros");
		assertThat(strike.getEstado()).isEqualTo(EstadoStrike.SALDADO);
		assertThat(strike.getPago().getEstado()).isEqualTo(EstadoPago.PENDIENTE);
		verifyNoInteractions(auditoriaService, notificacionService);
	}

	@Test
	void unStrikeYaAnuladoDevuelve409() {
		Strike strike = strikeActivo(5L);
		strike.anular();
		when(strikeRepository.findParaModificar(5L)).thenReturn(Optional.of(strike));

		assertStatus(() -> service.anularStrike(99L, 5L, "motivo"), HttpStatus.CONFLICT, "ya estaba anulado");
		verifyNoInteractions(auditoriaService, notificacionService);
	}

	@Test
	void anularUnStrikeAnulaSuCobroPendienteDesbloqueaAuditaYAvisa() {
		Strike strike = strikeActivo(5L);
		BloqueoCuenta bloqueo = new BloqueoCuenta(cliente, "acumulo 3 strikes activos");
		when(strikeRepository.findParaModificar(5L)).thenReturn(Optional.of(strike));
		when(strikeRepository.findByUsuarioIdAndEstado(10L, EstadoStrike.ACTIVO))
				.thenReturn(List.of(strikeActivo(6L), strikeActivo(8L)));
		when(bloqueoCuentaRepository.findByUsuarioIdAndActivoTrue(10L)).thenReturn(Optional.of(bloqueo));

		String detalle = service.anularStrike(99L, 5L, "fallo del anclaje");

		assertThat(strike.getEstado()).isEqualTo(EstadoStrike.ANULADO);
		assertThat(strike.getPago().getEstado()).isEqualTo(EstadoPago.ANULADO);
		assertThat(bloqueo.isActivo()).isFalse();
		assertThat(bloqueo.getAdminDesbloqueo()).isSameAs(admin);
		assertThat(detalle).isEqualTo("Strike del viaje #5 de juana10@ejemplo.com anulado junto con su cobro de $150;"
				+ " la cuenta quedó desbloqueada");
		verify(auditoriaService).registrar(99L, "ANULAR_STRIKE", "STRIKE", 5L, detalle, "fallo del anclaje");
		verify(notificacionService).crear(cliente, strike.getViaje(), TipoNotificacion.SOPORTE,
				"Anulamos tu strike del viaje #5. Motivo: fallo del anclaje");
	}

	/** El umbral es StrikeService.STRIKES_PARA_BLOQUEAR (3): con 3 activos la cuenta sigue bloqueada. */
	@ParameterizedTest(name = "con {0} strikes activos restantes, desbloquea = {1}")
	@CsvSource({ "0, true", "2, true", "3, false", "4, false" })
	void anularDesbloqueaSoloSiElUsuarioQuedaPorDebajoDelUmbral(int activosRestantes, boolean desbloquea) {
		Strike strike = strikeActivo(5L);
		BloqueoCuenta bloqueo = new BloqueoCuenta(cliente, "acumulo 3 strikes activos");
		when(strikeRepository.findParaModificar(5L)).thenReturn(Optional.of(strike));
		when(strikeRepository.findByUsuarioIdAndEstado(10L, EstadoStrike.ACTIVO))
				.thenReturn(Collections.nCopies(activosRestantes, strikeActivo(6L)));
		lenient().when(bloqueoCuentaRepository.findByUsuarioIdAndActivoTrue(10L)).thenReturn(Optional.of(bloqueo));

		String detalle = service.anularStrike(99L, 5L, "motivo");

		assertThat(strike.getEstado()).isEqualTo(EstadoStrike.ANULADO);
		assertThat(bloqueo.isActivo()).isEqualTo(!desbloquea);
		assertThat(detalle.contains("desbloqueada")).isEqualTo(desbloquea);
	}

	@Test
	void anularSinBloqueoActivoNoDiceQueDesbloqueo() {
		Strike strike = strikeActivo(5L);
		when(strikeRepository.findParaModificar(5L)).thenReturn(Optional.of(strike));
		when(strikeRepository.findByUsuarioIdAndEstado(10L, EstadoStrike.ACTIVO)).thenReturn(List.of());
		when(bloqueoCuentaRepository.findByUsuarioIdAndActivoTrue(10L)).thenReturn(Optional.empty());

		String detalle = service.anularStrike(99L, 5L, "motivo");

		assertThat(detalle).doesNotContain("desbloqueada");
		assertThat(strike.getEstado()).isEqualTo(EstadoStrike.ANULADO);
	}

	@Test
	void unStrikeSinCobroSeAnulaSinMencionarPlata() {
		Viaje viaje = Datos.viajeEnCurso(5L, cliente, 45);
		Strike strike = Datos.conId(new Strike(cliente, viaje), 5L);
		when(strikeRepository.findParaModificar(5L)).thenReturn(Optional.of(strike));
		when(strikeRepository.findByUsuarioIdAndEstado(10L, EstadoStrike.ACTIVO)).thenReturn(List.of());

		String detalle = service.anularStrike(99L, 5L, "motivo");

		assertThat(strike.getEstado()).isEqualTo(EstadoStrike.ANULADO);
		assertThat(detalle).isEqualTo("Strike del viaje #5 de juana10@ejemplo.com anulado");
	}

	@Test
	void unCobroYaPagadoNoSeAnulaAunqueSeAnuleElStrike() {
		Strike strike = strikeActivo(5L);
		strike.getPago().confirmar("MP-1");
		when(strikeRepository.findParaModificar(5L)).thenReturn(Optional.of(strike));
		when(strikeRepository.findByUsuarioIdAndEstado(10L, EstadoStrike.ACTIVO)).thenReturn(List.of());

		String detalle = service.anularStrike(99L, 5L, "motivo");

		assertThat(strike.getPago().getEstado()).isEqualTo(EstadoPago.PAGADO);
		assertThat(detalle).doesNotContain("cobro");
	}

	// ------------------------------------------------------------------ confirmar pago

	@Test
	void confirmarUnPagoInexistenteDevuelve404() {
		when(pagoRepository.findById(3L)).thenReturn(Optional.empty());

		assertStatus(() -> service.confirmarPago(99L, 3L, "REF", "motivo"), HttpStatus.NOT_FOUND, "pago no encontrado");
		verifyNoInteractions(pagoService, auditoriaService);
	}

	@ParameterizedTest
	@EnumSource(value = EstadoPago.class, names = "PENDIENTE", mode = EnumSource.Mode.EXCLUDE)
	void soloSeConfirmaUnPagoPendiente(EstadoPago estado) {
		Pago pago = pago(ConceptoPago.TIEMPO_EXTRA);
		ReflectionTestUtils.setField(pago, "estado", estado);
		when(pagoRepository.findById(3L)).thenReturn(Optional.of(pago));

		assertStatus(() -> service.confirmarPago(99L, 3L, "REF", "motivo"), HttpStatus.CONFLICT,
				"solo se confirma un pago PENDIENTE, este esta " + estado);
		verifyNoInteractions(pagoService, auditoriaService, notificacionService);
	}

	@Test
	void noSeConfirmaUnPlanSiElUsuarioYaTieneUnoVigente() {
		Pago pago = pago(ConceptoPago.MEMBRESIA);
		when(pagoRepository.findById(3L)).thenReturn(Optional.of(pago));
		when(suscripcionUsuarioRepository.findByUsuarioIdAndEstadoAndFechaFinAfter(eq(10L), eq(EstadoSuscripcion.ACTIVA),
				any(Instant.class))).thenReturn(Optional.of(new SuscripcionUsuario(cliente, Datos.membresia(),
						Instant.now(), Instant.now().plus(Duration.ofDays(5)))));

		assertStatus(() -> service.confirmarPago(99L, 3L, "REF", "motivo"), HttpStatus.CONFLICT, "dos planes activos");
		verifyNoInteractions(pagoService, auditoriaService);
	}

	@Test
	void unPlanSinOtroVigenteSeConfirma() {
		Pago pago = pago(ConceptoPago.MEMBRESIA);
		when(pagoRepository.findById(3L)).thenReturn(Optional.of(pago));
		when(suscripcionUsuarioRepository.findByUsuarioIdAndEstadoAndFechaFinAfter(eq(10L), eq(EstadoSuscripcion.ACTIVA),
				any(Instant.class))).thenReturn(Optional.empty());

		service.confirmarPago(99L, 3L, "MP-9", "pago en efectivo");

		verify(pagoService).confirmar(admin, 3L, "MP-9");
	}

	@Test
	void unCobroDeTiempoExtraNoMiraLosPlanesDelUsuario() {
		when(pagoRepository.findById(3L)).thenReturn(Optional.of(pago(ConceptoPago.TIEMPO_EXTRA)));

		service.confirmarPago(99L, 3L, "MP-9", "motivo");

		verifyNoInteractions(suscripcionUsuarioRepository);
		verify(pagoService).confirmar(admin, 3L, "MP-9");
	}

	@ParameterizedTest(name = "referencia [{0}]")
	@NullAndEmptySource
	@ValueSource(strings = { "   ", "\t" })
	void sinReferenciaSeUsaUnaManualConElIdDelAdmin(String referencia) {
		when(pagoRepository.findById(3L)).thenReturn(Optional.of(pago(ConceptoPago.TIEMPO_EXTRA)));

		String detalle = service.confirmarPago(99L, 3L, referencia, "motivo");

		verify(pagoService).confirmar(admin, 3L, "MANUAL-ADMIN-99");
		assertThat(detalle).endsWith("(ref. MANUAL-ADMIN-99)");
	}

	@Test
	void confirmarPagoRecortaLaReferenciaAuditaYAvisa() {
		Pago pago = pago(ConceptoPago.TIEMPO_EXTRA);
		when(pagoRepository.findById(3L)).thenReturn(Optional.of(pago));

		String detalle = service.confirmarPago(99L, 3L, "  MP-123  ", "mostro el comprobante");

		verify(pagoService).confirmar(admin, 3L, "MP-123");
		assertThat(detalle).isEqualTo("Pago #3 de $150 de juana10@ejemplo.com confirmado a mano (ref. MP-123)");
		verify(auditoriaService).registrar(99L, "CONFIRMAR_PAGO", "PAGO", 3L, detalle, "mostro el comprobante");
		verify(notificacionService).crear(cliente, null, TipoNotificacion.SOPORTE,
				"Confirmamos tu pago de $150. Motivo: mostro el comprobante");
	}

	// ------------------------------------------------------------------ desbloquear

	@Test
	void desbloquearUnUsuarioInexistenteDevuelve404() {
		when(usuarioRepository.findById(10L)).thenReturn(Optional.empty());

		assertStatus(() -> service.desbloquear(99L, 10L, "motivo"), HttpStatus.NOT_FOUND, "usuario no encontrado");
		verifyNoInteractions(bloqueoCuentaRepository, auditoriaService);
	}

	@Test
	void desbloquearUnaCuentaSinBloqueoDevuelve409() {
		when(usuarioRepository.findById(10L)).thenReturn(Optional.of(cliente));
		when(bloqueoCuentaRepository.findByUsuarioIdAndActivoTrue(10L)).thenReturn(Optional.empty());

		assertStatus(() -> service.desbloquear(99L, 10L, "motivo"), HttpStatus.CONFLICT, "no esta bloqueada");
		verifyNoInteractions(auditoriaService, notificacionService);
	}

	@Test
	void desbloquearLevantaElBloqueoAuditaYAvisa() {
		BloqueoCuenta bloqueo = new BloqueoCuenta(cliente, "acumulo 3 strikes activos");
		when(usuarioRepository.findById(10L)).thenReturn(Optional.of(cliente));
		when(bloqueoCuentaRepository.findByUsuarioIdAndActivoTrue(10L)).thenReturn(Optional.of(bloqueo));

		String detalle = service.desbloquear(99L, 10L, "pago todo en efectivo");

		assertThat(bloqueo.isActivo()).isFalse();
		assertThat(bloqueo.getAdminDesbloqueo()).isSameAs(admin);
		assertThat(detalle).isEqualTo("Cuenta de juana10@ejemplo.com desbloqueada");
		verify(auditoriaService).registrar(99L, "DESBLOQUEAR_CUENTA", "USUARIO", 10L, detalle, "pago todo en efectivo");
		verify(notificacionService).crear(eq(cliente), eq(null), eq(TipoNotificacion.SOPORTE),
				argThat(m -> m.startsWith("Desbloqueamos tu cuenta") && m.endsWith("Motivo: pago todo en efectivo")));
	}

	@Test
	void siElAdminAutenticadoNoExisteNoSeDesbloqueaNada() {
		BloqueoCuenta bloqueo = new BloqueoCuenta(cliente, "acumulo 3 strikes activos");
		when(usuarioRepository.findById(10L)).thenReturn(Optional.of(cliente));
		when(usuarioRepository.findById(123L)).thenReturn(Optional.empty());
		when(bloqueoCuentaRepository.findByUsuarioIdAndActivoTrue(10L)).thenReturn(Optional.of(bloqueo));

		assertThatThrownBy(() -> service.desbloquear(123L, 10L, "motivo"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("usuario autenticado no encontrado");
		assertThat(bloqueo.isActivo()).isTrue();
		verifyNoInteractions(auditoriaService);
	}

	// ------------------------------------------------------------------ anclajes

	@Test
	void anclajeFueraDeServicioDelegaYAudita() {
		Anclaje anclaje = Datos.anclajeLibre(5L);
		when(anclajeRepository.findById(5L)).thenReturn(Optional.of(anclaje));

		String detalle = service.anclajeFueraDeServicio(99L, 5L, "no traba");

		verify(anclajeService).marcarFueraServicio(5L);
		assertThat(detalle).isEqualTo("Dock 5 de la estación 1 fuera de servicio");
		verify(auditoriaService).registrar(99L, "ANCLAJE_FUERA_SERVICIO", "ANCLAJE", 5L, detalle, "no traba");
	}

	@Test
	void habilitarAnclajeDelegaYAudita() {
		Anclaje anclaje = Datos.anclajeLibre(5L);
		when(anclajeRepository.findById(5L)).thenReturn(Optional.of(anclaje));

		String detalle = service.habilitarAnclaje(99L, 5L, "ya lo repararon");

		verify(anclajeService).habilitar(5L);
		assertThat(detalle).isEqualTo("Dock 5 de la estación 1 habilitado");
		verify(auditoriaService).registrar(99L, "HABILITAR_ANCLAJE", "ANCLAJE", 5L, detalle, "ya lo repararon");
	}

	@Test
	void siElAnclajeNoExisteNoQuedaRegistroDeAuditoria() {
		doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "anclaje no encontrado"))
				.when(anclajeService).marcarFueraServicio(5L);

		assertStatus(() -> service.anclajeFueraDeServicio(99L, 5L, "motivo"), HttpStatus.NOT_FOUND,
				"anclaje no encontrado");
		verifyNoInteractions(auditoriaService);
	}

	// ------------------------------------------------------------------ helpers

	private static void assertStatus(ThrowingCallable accion, HttpStatus status, String mensaje) {
		assertThatThrownBy(accion)
				.isInstanceOfSatisfying(ResponseStatusException.class,
						e -> assertThat(e.getStatusCode()).isEqualTo(status))
				.hasMessageContaining(mensaje);
	}

	private static CerrarViajeRequest enAnclaje(Long anclajeId, Instant fin, boolean condonar) {
		return new CerrarViajeRequest(anclajeId, null, null, fin, condonar, "el dock no trababa");
	}

	/** Strike ACTIVO del cliente con su cobro PENDIENTE de 150. */
	private Strike strikeActivo(long id) {
		Viaje viaje = Datos.viajeEnCurso(id, cliente, 45);
		Strike strike = Datos.conId(new Strike(cliente, viaje), id);
		strike.asociarPago(Datos.conId(new Pago(cliente, viaje, null, ConceptoPago.TIEMPO_EXTRA, new BigDecimal("150")), id));
		return strike;
	}

	private Pago pago(ConceptoPago concepto) {
		return Datos.conId(new Pago(cliente, null, concepto == ConceptoPago.MEMBRESIA ? Datos.membresia() : null, concepto,
				new BigDecimal("150")), 3L);
	}
}

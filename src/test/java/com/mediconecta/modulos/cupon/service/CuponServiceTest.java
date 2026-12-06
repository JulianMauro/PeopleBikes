package com.mediconecta.modulos.cupon.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.cupon.dto.CuponDto.CuponRequest;
import com.mediconecta.modulos.cupon.dto.CuponDto.CuponResponse;
import com.mediconecta.modulos.cupon.dto.CuponDto.PrevisualizacionCupon;
import com.mediconecta.modulos.cupon.entity.Cupon;
import com.mediconecta.modulos.cupon.entity.CuponCanje;
import com.mediconecta.modulos.cupon.entity.TipoCupon;
import com.mediconecta.modulos.cupon.repository.CuponCanjeRepository;
import com.mediconecta.modulos.cupon.repository.CuponRepository;
import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.entity.TipoMembresia;
import com.mediconecta.modulos.membresia.repository.MembresiaRepository;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.testutil.Datos;

/**
 * Reglas de los cupones: cuando un codigo se puede usar (activo, fechas, plan, topes de uso) y
 * el ABM del panel. Unit test puro: los repositorios y la auditoria son mocks.
 */
@ExtendWith(MockitoExtension.class)
class CuponServiceTest {

	private static final long USUARIO = 10L;
	private static final long ADMIN = 99L;

	@Mock
	private CuponRepository cuponRepository;
	@Mock
	private CuponCanjeRepository canjeRepository;
	@Mock
	private MembresiaRepository membresiaRepository;
	@Mock
	private AuditoriaService auditoriaService;

	private CuponService service;

	/** Plan id 1, $1000. */
	private Membresia diario;
	/** Plan id 2, $5000. */
	private Membresia semanal;

	@BeforeEach
	void setUp() {
		service = new CuponService(cuponRepository, canjeRepository, membresiaRepository, auditoriaService);
		diario = Datos.membresia();
		semanal = Datos.conId(new Membresia("Semanal", TipoMembresia.SEMANAL, 45, new BigDecimal("5000"),
				BigDecimal.TEN, 10, 0), 2L);
	}

	// ------------------------------------------------------------------ armado de datos

	private static Instant enMinutos(Integer minutos) {
		return minutos == null ? null : Instant.now().plus(Duration.ofMinutes(minutos));
	}

	private static Cupon cupon(long id, String codigo, TipoCupon tipo, String valor, Membresia plan, Instant desde,
			Instant hasta, Integer usosMaximos) {
		return Datos.conId(new Cupon(codigo, "promo", tipo, new BigDecimal(valor), plan, desde, hasta, usosMaximos), id);
	}

	/** Cupon del 20 %, para cualquier plan, sin fechas ni tope. */
	private static Cupon cuponSimple() {
		return cupon(7L, "VERANO20", TipoCupon.PORCENTAJE, "20", null, null, null, null);
	}

	private void existe(Cupon cupon) {
		when(cuponRepository.findByCodigo(cupon.getCodigo())).thenReturn(Optional.of(cupon));
	}

	private static CuponRequest request(String codigo, TipoCupon tipo, String valor, Long membresiaId, Instant desde,
			Instant hasta, Integer usosMaximos) {
		return new CuponRequest(codigo, "desc", tipo, new BigDecimal(valor), membresiaId, desde, hasta, usosMaximos);
	}

	private static void assertStatus(ThrowingCallable accion, HttpStatus status, String mensaje) {
		assertThatThrownBy(accion)
				.isInstanceOf(ResponseStatusException.class)
				.hasMessageContaining(mensaje)
				.satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(status));
	}

	// ------------------------------------------------------------------ validar (lo usa el cliente al contratar)

	@Test
	void unCuponActivoSinRestriccionesEsValidoYSeBuscaConElCodigoNormalizado() {
		Cupon cupon = cuponSimple();
		existe(cupon);

		Cupon validado = service.validar("  verano 20 ", diario, USUARIO);

		assertThat(validado).isSameAs(cupon);
		verify(cuponRepository).findByCodigo("VERANO20");
		// Sin tope de usos no hace falta contar los canjes totales.
		verify(canjeRepository, never()).contarUsos(anyLong());
	}

	@Test
	void unCodigoQueNoExisteDa404() {
		when(cuponRepository.findByCodigo("NOEXISTE")).thenReturn(Optional.empty());

		assertStatus(() -> service.validar("noexiste", diario, USUARIO), HttpStatus.NOT_FOUND, "no existe");
	}

	@Test
	void unCuponDesactivadoDa409() {
		Cupon cupon = cuponSimple();
		cupon.desactivar();
		existe(cupon);

		assertStatus(() -> service.validar("VERANO20", diario, USUARIO), HttpStatus.CONFLICT, "no está activo");
	}

	/**
	 * Ventana de vigencia, en minutos desde ahora (vacio = sin limite). El fin es exclusivo: un
	 * cupon que vence "hace un minuto" ya no sirve.
	 */
	@ParameterizedTest(name = "desde {0} min, hasta {1} min -> {2}")
	@CsvSource(nullValues = "-", value = {
			"-,    -,    OK",
			"-60,  -,    OK",
			"-60,  60,   OK",
			"-,    60,   OK",
			"60,   -,    todavía no está vigente",
			"60,   120,  todavía no está vigente",
			"-,    -1,   venció",
			"-120, -60,  venció" })
	void laVentanaDeVigenciaDecideSiElCuponSirve(Integer desde, Integer hasta, String esperado) {
		Cupon cupon = cupon(7L, "VENTANA", TipoCupon.PORCENTAJE, "10", null, enMinutos(desde), enMinutos(hasta), null);
		existe(cupon);

		if (esperado.equals("OK")) {
			assertThat(service.validar("VENTANA", diario, USUARIO)).isSameAs(cupon);
		} else {
			assertStatus(() -> service.validar("VENTANA", diario, USUARIO), HttpStatus.CONFLICT, esperado);
		}
	}

	@Test
	void unCuponDeOtroPlanDa409YNombraElPlanCorrecto() {
		Cupon soloSemanal = cupon(7L, "SEMANA", TipoCupon.PORCENTAJE, "10", semanal, null, null, null);
		existe(soloSemanal);

		assertStatus(() -> service.validar("SEMANA", diario, USUARIO), HttpStatus.CONFLICT,
				"solo para el plan Semanal");
	}

	@Test
	void unCuponDeUnPlanSirveParaEsePlan() {
		Cupon soloSemanal = cupon(7L, "SEMANA", TipoCupon.PORCENTAJE, "10", semanal, null, null, null);
		existe(soloSemanal);

		assertThat(service.validar("SEMANA", semanal, USUARIO)).isSameAs(soloSemanal);
	}

	/** Tope total de canjes: con usos == tope ya no se puede (el limite es inclusivo). */
	@ParameterizedTest(name = "tope {0}, usados {1} -> sirve: {2}")
	@CsvSource({ "1, 0, true", "1, 1, false", "5, 4, true", "5, 5, false", "5, 6, false" })
	void elTopeDeUsosTotalesSeRespeta(int tope, long usados, boolean sirve) {
		Cupon cupon = cupon(7L, "TOPE", TipoCupon.MONTO_FIJO, "100", null, null, null, tope);
		existe(cupon);
		when(canjeRepository.contarUsos(7L)).thenReturn(usados);

		if (sirve) {
			assertThat(service.validar("TOPE", diario, USUARIO)).isSameAs(cupon);
		} else {
			assertStatus(() -> service.validar("TOPE", diario, USUARIO), HttpStatus.CONFLICT,
					"todas las veces posibles");
		}
	}

	/** Cada usuario lo puede usar una sola vez, aunque el cupon tenga usos de sobra. */
	@ParameterizedTest(name = "el usuario ya lo uso {0} veces -> sirve: {1}")
	@CsvSource({ "0, true", "1, false", "2, false" })
	void cadaUsuarioUsaElCuponUnaSolaVez(long usosDelUsuario, boolean sirve) {
		Cupon cupon = cuponSimple();
		existe(cupon);
		when(canjeRepository.contarUsosDelUsuario(7L, USUARIO)).thenReturn(usosDelUsuario);

		if (sirve) {
			assertThat(service.validar("VERANO20", diario, USUARIO)).isSameAs(cupon);
		} else {
			assertStatus(() -> service.validar("VERANO20", diario, USUARIO), HttpStatus.CONFLICT, "ya usaste");
		}
	}

	// ------------------------------------------------------------------ previsualizar

	/** Lo que ve el cliente antes de pagar, para cada tipo de descuento sobre el plan de $1000. */
	@ParameterizedTest(name = "{0} {1} sobre $1000 -> descuento {2}, paga {3}")
	@CsvSource({
			"PORCENTAJE, 20,   200.00, 800.00",
			"PORCENTAJE, 100,  1000.00, 0.00",
			"MONTO_FIJO, 300,  300,    700",
			"MONTO_FIJO, 1500, 1000,   0" })
	void previsualizarMuestraDescuentoYPrecioFinal(TipoCupon tipo, String valor, String descuento, String precioFinal) {
		Cupon cupon = cupon(7L, "PROMO", tipo, valor, null, null, null, null);
		existe(cupon);
		when(membresiaRepository.findById(1L)).thenReturn(Optional.of(diario));

		PrevisualizacionCupon vista = service.previsualizar(USUARIO, "promo", 1L);

		assertThat(vista.codigo()).isEqualTo("PROMO");
		assertThat(vista.descripcion()).isEqualTo("promo");
		assertThat(vista.precioOriginal()).isEqualByComparingTo("1000");
		assertThat(vista.descuento()).isEqualByComparingTo(descuento);
		assertThat(vista.precioFinal()).isEqualByComparingTo(precioFinal);
	}

	@Test
	void previsualizarConUnPlanInexistenteDa404() {
		when(membresiaRepository.findById(50L)).thenReturn(Optional.empty());

		assertStatus(() -> service.previsualizar(USUARIO, "VERANO20", 50L), HttpStatus.NOT_FOUND,
				"membresia no encontrada");
		verify(cuponRepository, never()).findByCodigo(any());
	}

	@Test
	void previsualizarUnCuponInvalidoPropagaElMotivo() {
		Cupon cupon = cuponSimple();
		cupon.desactivar();
		existe(cupon);
		when(membresiaRepository.findById(1L)).thenReturn(Optional.of(diario));

		assertStatus(() -> service.previsualizar(USUARIO, "VERANO20", 1L), HttpStatus.CONFLICT, "no está activo");
	}

	// ------------------------------------------------------------------ registrarCanje

	@Test
	void registrarCanjeGuardaQuienEnQuePagoYCuantoSeDescontó() {
		Cupon cupon = cuponSimple();
		Usuario cliente = Datos.cliente(USUARIO);
		Pago pago = Datos.conId(new Pago(cliente, null, diario, ConceptoPago.MEMBRESIA, new BigDecimal("800")), 5L);

		service.registrarCanje(cupon, cliente, pago, new BigDecimal("200"));

		ArgumentCaptor<CuponCanje> canje = ArgumentCaptor.forClass(CuponCanje.class);
		verify(canjeRepository).save(canje.capture());
		assertThat(canje.getValue().getCupon()).isSameAs(cupon);
		assertThat(canje.getValue().getUsuario()).isSameAs(cliente);
		assertThat(canje.getValue().getPago()).isSameAs(pago);
		assertThat(canje.getValue().getDescuento()).isEqualByComparingTo("200");
		assertThat(canje.getValue().getFecha()).isNotNull();
	}

	// ------------------------------------------------------------------ listar (panel)

	@Test
	void listarOrdenaDelMasNuevoAlMasViejoYCuentaLosUsos() {
		Cupon viejo = cupon(1L, "VIEJO", TipoCupon.PORCENTAJE, "10", null, null, null, null);
		Cupon medio = cupon(2L, "MEDIO", TipoCupon.PORCENTAJE, "10", semanal, null, null, null);
		Cupon nuevo = cupon(3L, "NUEVO", TipoCupon.PORCENTAJE, "10", null, null, null, null);
		ReflectionTestUtils.setField(viejo, "fechaCreacion", Instant.now().minus(Duration.ofDays(3)));
		ReflectionTestUtils.setField(medio, "fechaCreacion", Instant.now().minus(Duration.ofDays(2)));
		ReflectionTestUtils.setField(nuevo, "fechaCreacion", Instant.now().minus(Duration.ofDays(1)));
		when(cuponRepository.findAll()).thenReturn(List.of(medio, viejo, nuevo));
		when(canjeRepository.contarUsos(1L)).thenReturn(0L);
		when(canjeRepository.contarUsos(2L)).thenReturn(4L);
		when(canjeRepository.contarUsos(3L)).thenReturn(1L);

		List<CuponResponse> lista = service.listar();

		assertThat(lista).extracting(CuponResponse::codigo).containsExactly("NUEVO", "MEDIO", "VIEJO");
		assertThat(lista).extracting(CuponResponse::usos).containsExactly(1L, 4L, 0L);
		assertThat(lista.get(1).membresiaId()).isEqualTo(2L);
		assertThat(lista.get(1).membresiaNombre()).isEqualTo("Semanal");
		assertThat(lista.get(0).membresiaId()).isNull();
	}

	static Stream<Arguments> casosUtilizable() {
		return Stream.of(
				Arguments.of("activo sin limites", true, null, null, null, 0L, true),
				Arguments.of("desactivado", false, null, null, null, 0L, false),
				Arguments.of("ya empezo", true, -60, null, null, 0L, true),
				Arguments.of("todavia no empieza", true, 60, null, null, 0L, false),
				Arguments.of("todavia no vence", true, null, 60, null, 0L, true),
				Arguments.of("vencido", true, null, -1, null, 0L, false),
				Arguments.of("le queda un uso", true, null, null, 3, 2L, true),
				Arguments.of("usos agotados", true, null, null, 3, 3L, false));
	}

	/** "utilizable" en el panel sigue las mismas reglas que validar: activo, en fecha y con usos. */
	@ParameterizedTest(name = "{0} -> utilizable: {6}")
	@MethodSource("casosUtilizable")
	void elPanelMarcaSiElCuponEsUtilizable(String caso, boolean activo, Integer desde, Integer hasta, Integer tope,
			long usos, boolean utilizable) {
		Cupon cupon = cupon(7L, "X", TipoCupon.PORCENTAJE, "10", null, enMinutos(desde), enMinutos(hasta), tope);
		if (!activo) {
			cupon.desactivar();
		}
		when(cuponRepository.findAll()).thenReturn(List.of(cupon));
		when(canjeRepository.contarUsos(7L)).thenReturn(usos);

		CuponResponse respuesta = service.listar().get(0);

		assertThat(respuesta.utilizable()).isEqualTo(utilizable);
		assertThat(respuesta.activo()).isEqualTo(activo);
		assertThat(respuesta.usos()).isEqualTo(usos);
	}

	// ------------------------------------------------------------------ crear

	@Test
	void crearGuardaElCuponNormalizadoYLoAudita() {
		when(cuponRepository.existsByCodigo("OTONO15")).thenReturn(false);
		when(membresiaRepository.findById(2L)).thenReturn(Optional.of(semanal));
		when(cuponRepository.save(any(Cupon.class))).thenAnswer(inv -> Datos.conId(inv.getArgument(0), 40L));
		Instant desde = enMinutos(-60);
		Instant hasta = enMinutos(60 * 24);

		CuponResponse creado = service.crear(ADMIN,
				request("otono 15", TipoCupon.PORCENTAJE, "15", 2L, desde, hasta, 100));

		assertThat(creado.id()).isEqualTo(40L);
		assertThat(creado.codigo()).isEqualTo("OTONO15");
		assertThat(creado.tipo()).isEqualTo(TipoCupon.PORCENTAJE);
		assertThat(creado.valor()).isEqualByComparingTo("15");
		assertThat(creado.membresiaId()).isEqualTo(2L);
		assertThat(creado.vigenteDesde()).isEqualTo(desde);
		assertThat(creado.vigenteHasta()).isEqualTo(hasta);
		assertThat(creado.usosMaximos()).isEqualTo(100);
		assertThat(creado.activo()).isTrue();
		assertThat(creado.utilizable()).isTrue();
		verify(auditoriaService).registrar(ADMIN, "CREAR_CUPON", "CUPON", 40L, "Cupón OTONO15");
	}

	@Test
	void crearSinPlanNoBuscaNingunaMembresia() {
		when(cuponRepository.save(any(Cupon.class))).thenAnswer(inv -> Datos.conId(inv.getArgument(0), 41L));

		CuponResponse creado = service.crear(ADMIN, request("FIJO", TipoCupon.MONTO_FIJO, "500", null, null, null, null));

		assertThat(creado.membresiaId()).isNull();
		verify(membresiaRepository, never()).findById(any());
	}

	@Test
	void crearConUnCodigoRepetidoDa409YNoGuardaNada() {
		when(cuponRepository.existsByCodigo("VERANO20")).thenReturn(true);

		assertStatus(() -> service.crear(ADMIN, request("verano20", TipoCupon.PORCENTAJE, "20", null, null, null, null)),
				HttpStatus.CONFLICT, "ya existe un cupón con ese código");
		verify(cuponRepository, never()).save(any());
		verify(auditoriaService, never()).registrar(anyLong(), anyString(), anyString(), anyLong(), anyString());
	}

	@Test
	void crearConUnPlanInexistenteDa404() {
		when(membresiaRepository.findById(77L)).thenReturn(Optional.empty());

		assertStatus(() -> service.crear(ADMIN, request("X1", TipoCupon.PORCENTAJE, "20", 77L, null, null, null)),
				HttpStatus.NOT_FOUND, "membresia no encontrada");
		verify(cuponRepository, never()).save(any());
	}

	/** Un porcentaje va de 0 a 100 (100 incluido); un monto fijo no tiene ese techo. */
	@ParameterizedTest(name = "{0} {1} -> valido: {2}")
	@CsvSource({
			"PORCENTAJE, 100,    true",
			"PORCENTAJE, 100.01, false",
			"PORCENTAJE, 150,    false",
			"MONTO_FIJO, 150,    true" })
	void elValorDeUnPorcentajeNoPuedeSuperar100(TipoCupon tipo, String valor, boolean valido) {
		CuponRequest pedido = request("TOPE100", tipo, valor, null, null, null, null);
		if (valido) {
			when(cuponRepository.save(any(Cupon.class))).thenAnswer(inv -> Datos.conId(inv.getArgument(0), 42L));
			assertThat(service.crear(ADMIN, pedido).valor()).isEqualByComparingTo(valor);
		} else {
			assertStatus(() -> service.crear(ADMIN, pedido), HttpStatus.BAD_REQUEST, "no puede superar el 100");
			verify(cuponRepository, never()).save(any());
		}
	}

	/** El fin tiene que ser estrictamente posterior al inicio; si falta alguna de las dos no se compara. */
	@ParameterizedTest(name = "desde {0} min, hasta {1} min -> valido: {2}")
	@CsvSource(nullValues = "-", value = {
			"0,   60,  true",
			"0,   0,   false",
			"60,  0,   false",
			"-,   0,   true",
			"0,   -,   true" })
	void laFechaDeFinTieneQueSerPosteriorALaDeInicio(Integer desde, Integer hasta, boolean valido) {
		Instant base = Instant.parse("2030-01-01T00:00:00Z");
		Instant inicio = desde == null ? null : base.plus(Duration.ofMinutes(desde));
		Instant fin = hasta == null ? null : base.plus(Duration.ofMinutes(hasta));
		CuponRequest pedido = request("FECHAS", TipoCupon.MONTO_FIJO, "100", null, inicio, fin, null);
		if (valido) {
			when(cuponRepository.save(any(Cupon.class))).thenAnswer(inv -> Datos.conId(inv.getArgument(0), 43L));
			assertThat(service.crear(ADMIN, pedido).codigo()).isEqualTo("FECHAS");
		} else {
			assertStatus(() -> service.crear(ADMIN, pedido), HttpStatus.BAD_REQUEST, "posterior a la de inicio");
			verify(cuponRepository, never()).save(any());
		}
	}

	// ------------------------------------------------------------------ actualizar

	@Test
	void actualizarCambiaLosDatosYLoAudita() {
		Cupon cupon = cuponSimple();
		when(cuponRepository.findById(7L)).thenReturn(Optional.of(cupon));
		when(cuponRepository.existsByCodigo("INVIERNO")).thenReturn(false);
		when(membresiaRepository.findById(1L)).thenReturn(Optional.of(diario));

		CuponResponse editado = service.actualizar(ADMIN, 7L,
				request("invierno", TipoCupon.MONTO_FIJO, "250", 1L, null, null, 3));

		assertThat(editado.codigo()).isEqualTo("INVIERNO");
		assertThat(cupon.getCodigo()).isEqualTo("INVIERNO");
		assertThat(cupon.getTipo()).isEqualTo(TipoCupon.MONTO_FIJO);
		assertThat(cupon.getValor()).isEqualByComparingTo("250");
		assertThat(cupon.getMembresia()).isSameAs(diario);
		assertThat(cupon.getUsosMaximos()).isEqualTo(3);
		verify(auditoriaService).registrar(ADMIN, "EDITAR_CUPON", "CUPON", 7L, "Cupón INVIERNO editado");
	}

	@Test
	void actualizarSinCambiarElCodigoNoChequeaDuplicados() {
		Cupon cupon = cuponSimple();
		when(cuponRepository.findById(7L)).thenReturn(Optional.of(cupon));

		service.actualizar(ADMIN, 7L, request("verano20", TipoCupon.PORCENTAJE, "25", null, null, null, null));

		assertThat(cupon.getValor()).isEqualByComparingTo("25");
		verify(cuponRepository, never()).existsByCodigo(any());
	}

	@Test
	void actualizarAUnCodigoDeOtroCuponDa409YNoCambiaNada() {
		Cupon cupon = cuponSimple();
		when(cuponRepository.findById(7L)).thenReturn(Optional.of(cupon));
		when(cuponRepository.existsByCodigo("OTRO")).thenReturn(true);

		assertStatus(() -> service.actualizar(ADMIN, 7L, request("otro", TipoCupon.PORCENTAJE, "50", null, null, null, null)),
				HttpStatus.CONFLICT, "ya existe un cupón con ese código");
		assertThat(cupon.getCodigo()).isEqualTo("VERANO20");
		assertThat(cupon.getValor()).isEqualByComparingTo("20");
		verify(auditoriaService, never()).registrar(anyLong(), anyString(), anyString(), anyLong(), anyString());
	}

	@Test
	void actualizarUnCuponInexistenteDa404() {
		when(cuponRepository.findById(8L)).thenReturn(Optional.empty());

		assertStatus(() -> service.actualizar(ADMIN, 8L, request("X", TipoCupon.PORCENTAJE, "5", null, null, null, null)),
				HttpStatus.NOT_FOUND, "cupon no encontrado");
	}

	@Test
	void actualizarValidaElPedidoAntesDeBuscarElCupon() {
		assertStatus(() -> service.actualizar(ADMIN, 7L, request("X", TipoCupon.PORCENTAJE, "101", null, null, null, null)),
				HttpStatus.BAD_REQUEST, "no puede superar el 100");
		verify(cuponRepository, never()).findById(any());
	}

	// ------------------------------------------------------------------ cambiarEstado

	@Test
	void desactivarYReactivarUnCuponQuedaAuditado() {
		Cupon cupon = cuponSimple();
		when(cuponRepository.findById(7L)).thenReturn(Optional.of(cupon));

		service.cambiarEstado(ADMIN, 7L, false);
		assertThat(cupon.isActivo()).isFalse();
		verify(auditoriaService).registrar(ADMIN, "DESACTIVAR_CUPON", "CUPON", 7L, "Cupón VERANO20 desactivado");

		service.cambiarEstado(ADMIN, 7L, true);
		assertThat(cupon.isActivo()).isTrue();
		verify(auditoriaService).registrar(ADMIN, "ACTIVAR_CUPON", "CUPON", 7L, "Cupón VERANO20 activado");
	}

	@Test
	void cambiarElEstadoDeUnCuponInexistenteDa404() {
		when(cuponRepository.findById(8L)).thenReturn(Optional.empty());

		assertStatus(() -> service.cambiarEstado(ADMIN, 8L, true), HttpStatus.NOT_FOUND, "cupon no encontrado");
		verify(auditoriaService, never()).registrar(eq(ADMIN), anyString(), anyString(), anyLong(), anyString());
	}
}

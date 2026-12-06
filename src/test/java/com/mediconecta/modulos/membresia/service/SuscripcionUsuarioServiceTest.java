package com.mediconecta.modulos.membresia.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.cupon.entity.Cupon;
import com.mediconecta.modulos.cupon.entity.TipoCupon;
import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.membresia.entity.TipoMembresia;
import com.mediconecta.modulos.membresia.repository.MembresiaRepository;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.pago.dto.PagoResponse;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.service.PagoService;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.testutil.Datos;

/** El bug: cada clic en "Contratar" generaba otro pago de plan, y pagandolos se compraban varios. */
@ExtendWith(MockitoExtension.class)
class SuscripcionUsuarioServiceTest {

	@Mock
	private SuscripcionUsuarioRepository suscripcionUsuarioRepository;
	@Mock
	private MembresiaRepository membresiaRepository;
	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private PagoService pagoService;
	@Mock
	private com.mediconecta.modulos.cupon.service.CuponService cuponService;

	private SuscripcionUsuarioService service;
	private Usuario cliente;
	private Membresia diario;
	private Membresia semanal;

	@BeforeEach
	void setUp() {
		service = new SuscripcionUsuarioService(suscripcionUsuarioRepository, membresiaRepository, usuarioRepository,
				pagoService, cuponService);
		cliente = Datos.cliente(10L);
		diario = Datos.membresia();
		semanal = Datos.conId(new Membresia("Semanal", TipoMembresia.SEMANAL, 45, new BigDecimal("5000"),
				new BigDecimal("10"), 10, 0), 2L);
		when(usuarioRepository.findByIdParaActualizar(10L)).thenReturn(Optional.of(cliente));
	}

	@Test
	void contratarSinNadaPendienteGeneraElPago() {
		Pago nuevo = Datos.conId(new Pago(cliente, null, diario, ConceptoPago.MEMBRESIA, diario.getPrecio()), 5L);
		when(membresiaRepository.findById(1L)).thenReturn(Optional.of(diario));
		when(pagoService.crear(cliente, null, diario, ConceptoPago.MEMBRESIA, diario.getPrecio())).thenReturn(nuevo);

		PagoResponse pago = service.contratar(10L, 1L);

		assertThat(pago.id()).isEqualTo(5L);
	}

	/** Doble clic o reintento: devuelve el mismo pago, no crea otro. */
	@Test
	void contratarDeNuevoElMismoPlanDevuelveElPagoPendiente() {
		Pago pendiente = Datos.conId(new Pago(cliente, null, diario, ConceptoPago.MEMBRESIA, diario.getPrecio()), 5L);
		when(membresiaRepository.findById(1L)).thenReturn(Optional.of(diario));
		when(pagoService.buscarMembresiaPendiente(10L)).thenReturn(Optional.of(pendiente));

		PagoResponse pago = service.contratar(10L, 1L);

		assertThat(pago.id()).isEqualTo(5L);
		verify(pagoService, never()).crear(any(), any(), any(), any(), any());
	}

	@Test
	void conUnPagoDePlanPendienteNoSePuedeContratarOtroPlan() {
		Pago pendiente = Datos.conId(new Pago(cliente, null, diario, ConceptoPago.MEMBRESIA, diario.getPrecio()), 5L);
		when(membresiaRepository.findById(2L)).thenReturn(Optional.of(semanal));
		when(pagoService.buscarMembresiaPendiente(10L)).thenReturn(Optional.of(pendiente));

		assertThatThrownBy(() -> service.contratar(10L, 2L))
				.isInstanceOf(ResponseStatusException.class)
				.hasMessageContaining("pago pendiente")
				.satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
		verify(pagoService, never()).crear(any(), any(), any(), any(), any());
	}

	private static void assertStatus(ThrowingCallable accion, HttpStatus status, String mensaje) {
		assertThatThrownBy(accion)
				.isInstanceOf(ResponseStatusException.class)
				.hasMessageContaining(mensaje)
				.satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(status));
	}

	@Test
	void contratarUnPlanInexistenteDa404() {
		when(membresiaRepository.findById(9L)).thenReturn(Optional.empty());

		assertStatus(() -> service.contratar(10L, 9L), HttpStatus.NOT_FOUND, "membresia no encontrada");
		verify(pagoService, never()).crear(any(), any(), any(), any(), any());
	}

	@Test
	void unPlanDesactivadoNoSePuedeContratar() {
		diario.desactivar();
		when(membresiaRepository.findById(1L)).thenReturn(Optional.of(diario));

		assertStatus(() -> service.contratar(10L, 1L), HttpStatus.CONFLICT, "no esta activa");
		verify(pagoService, never()).crear(any(), any(), any(), any(), any());
	}

	@Test
	void conUnPlanVigenteNoSePuedeContratarOtro() {
		SuscripcionUsuario vigente = new SuscripcionUsuario(cliente, diario, Instant.now(),
				Instant.now().plus(1, ChronoUnit.DAYS));
		when(membresiaRepository.findById(2L)).thenReturn(Optional.of(semanal));
		when(suscripcionUsuarioRepository.findByUsuarioIdAndEstadoAndFechaFinAfter(eq(10L),
				eq(EstadoSuscripcion.ACTIVA), any())).thenReturn(Optional.of(vigente));

		assertStatus(() -> service.contratar(10L, 2L), HttpStatus.CONFLICT, "ya tenes un plan vigente");
		verify(pagoService, never()).buscarMembresiaPendiente(any());
		verify(pagoService, never()).crear(any(), any(), any(), any(), any());
	}

	/** Un codigo de cupon en blanco es lo mismo que no mandar cupon: se paga el precio de lista. */
	@ParameterizedTest(name = "cupon \"{0}\" -> precio de lista")
	@NullAndEmptySource
	@ValueSource(strings = { "   " })
	void sinCuponSePagaElPrecioCompleto(String cupon) {
		Pago nuevo = Datos.conId(new Pago(cliente, null, semanal, ConceptoPago.MEMBRESIA, semanal.getPrecio()), 6L);
		when(membresiaRepository.findById(2L)).thenReturn(Optional.of(semanal));
		when(pagoService.crear(cliente, null, semanal, ConceptoPago.MEMBRESIA, new BigDecimal("5000"))).thenReturn(nuevo);

		PagoResponse pago = service.contratar(10L, 2L, cupon);

		assertThat(pago.monto()).isEqualByComparingTo("5000");
		verify(cuponService, never()).validar(any(), any(), any());
	}

	@Test
	void conUnCuponElPagoNaceConElDescuentoYQuedaRegistradoElCanje() {
		Cupon cupon = Datos.conId(new Cupon("PROMO20", null, TipoCupon.PORCENTAJE, new BigDecimal("20"), null, null,
				null, null), 3L);
		Pago conDescuento = Datos.conId(new Pago(cliente, null, semanal, ConceptoPago.MEMBRESIA, new BigDecimal("4000")), 6L);
		when(membresiaRepository.findById(2L)).thenReturn(Optional.of(semanal));
		when(cuponService.validar("promo20", semanal, 10L)).thenReturn(cupon);
		when(pagoService.crear(eq(cliente), eq(null), eq(semanal), eq(ConceptoPago.MEMBRESIA), any())).thenReturn(conDescuento);

		PagoResponse pago = service.contratar(10L, 2L, "promo20");

		assertThat(pago.id()).isEqualTo(6L);
		ArgumentCaptor<BigDecimal> monto = ArgumentCaptor.forClass(BigDecimal.class);
		verify(pagoService).crear(eq(cliente), eq(null), eq(semanal), eq(ConceptoPago.MEMBRESIA), monto.capture());
		assertThat(monto.getValue()).isEqualByComparingTo("4000");
		ArgumentCaptor<BigDecimal> descuento = ArgumentCaptor.forClass(BigDecimal.class);
		verify(cuponService).registrarCanje(eq(cupon), eq(cliente), eq(conDescuento), descuento.capture());
		assertThat(descuento.getValue()).isEqualByComparingTo("1000");
		// Queda pendiente: hay que pagar los $4000 por la pasarela.
		verify(pagoService, never()).confirmarPorPasarela(any(), any());
	}

	/** Mercado Pago no cobra $0: si el cupon cubre todo, el pago se confirma en el acto. */
	@Test
	void unCuponQueCubreTodoConfirmaElPagoEnElActo() {
		Cupon gratis = Datos.conId(new Cupon("GRATIS", null, TipoCupon.PORCENTAJE, new BigDecimal("100"), null, null,
				null, null), 4L);
		Pago deCero = Datos.conId(new Pago(cliente, null, semanal, ConceptoPago.MEMBRESIA, BigDecimal.ZERO), 7L);
		PagoResponse confirmado = PagoResponse.desde(deCero);
		when(membresiaRepository.findById(2L)).thenReturn(Optional.of(semanal));
		when(cuponService.validar("GRATIS", semanal, 10L)).thenReturn(gratis);
		when(pagoService.crear(eq(cliente), eq(null), eq(semanal), eq(ConceptoPago.MEMBRESIA), any())).thenReturn(deCero);
		when(pagoService.confirmarPorPasarela(7L, "CUPON-GRATIS")).thenReturn(confirmado);

		PagoResponse pago = service.contratar(10L, 2L, "GRATIS");

		assertThat(pago).isSameAs(confirmado);
		verify(cuponService).registrarCanje(eq(gratis), eq(cliente), eq(deCero), any());
	}

	@Test
	void unCuponInvalidoNoGeneraPagoNiCanje() {
		when(membresiaRepository.findById(2L)).thenReturn(Optional.of(semanal));
		when(cuponService.validar("VIEJO", semanal, 10L))
				.thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "el cupón venció"));

		assertStatus(() -> service.contratar(10L, 2L, "VIEJO"), HttpStatus.CONFLICT, "venció");
		verify(pagoService, never()).crear(any(), any(), any(), any(), any());
		verify(cuponService, never()).registrarCanje(any(), any(), any(), any());
	}
}

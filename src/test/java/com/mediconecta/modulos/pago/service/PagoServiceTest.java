package com.mediconecta.modulos.pago.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.repository.PagoRepository;
import com.mediconecta.modulos.strike.entity.EstadoStrike;
import com.mediconecta.modulos.strike.entity.Strike;
import com.mediconecta.modulos.strike.repository.StrikeRepository;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.viaje.entity.Viaje;
import com.mediconecta.testutil.Datos;

@ExtendWith(MockitoExtension.class)
class PagoServiceTest {

	@Mock
	private PagoRepository pagoRepository;
	@Mock
	private StrikeRepository strikeRepository;
	@Mock
	private SuscripcionUsuarioRepository suscripcionUsuarioRepository;

	private PagoService pagoService;
	private Usuario cliente;

	@BeforeEach
	void setUp() {
		pagoService = new PagoService(pagoRepository, strikeRepository, suscripcionUsuarioRepository);
		cliente = Datos.cliente(10L);
	}

	/** Si no, pagar un cobro que soporte anulo saldaria un strike que ya no existe. */
	@Test
	void unPagoAnuladoNoSePuedeConfirmar() {
		Pago pago = Datos.conId(new Pago(cliente, null, null, ConceptoPago.TIEMPO_EXTRA, BigDecimal.TEN), 3L);
		pago.anular();
		when(pagoRepository.findByIdParaActualizar(3L)).thenReturn(Optional.of(pago));

		assertThatThrownBy(() -> pagoService.confirmar(cliente, 3L, "REF"))
				.isInstanceOf(ResponseStatusException.class)
				.hasMessageContaining("anulado");
		assertThat(pago.getEstado()).isEqualTo(EstadoPago.ANULADO);
		verify(strikeRepository, never()).findByPagoId(anyLong());
	}

	@Test
	void pagarElTiempoExtraSaldaElStrike() {
		Viaje viaje = Datos.viajeEnCurso(7L, cliente, 45);
		Pago pago = Datos.conId(new Pago(cliente, viaje, null, ConceptoPago.TIEMPO_EXTRA, BigDecimal.TEN), 3L);
		Strike strike = new Strike(cliente, viaje);
		strike.asociarPago(pago);
		when(pagoRepository.findByIdParaActualizar(3L)).thenReturn(Optional.of(pago));
		when(strikeRepository.findByPagoId(3L)).thenReturn(Optional.of(strike));

		pagoService.confirmar(cliente, 3L, "REF");

		assertThat(pago.getEstado()).isEqualTo(EstadoPago.PAGADO);
		assertThat(strike.getEstado()).isEqualTo(EstadoStrike.SALDADO);
	}

	/** Webhook repetido de MP (o webhook + retorno del checkout): una sola suscripcion. */
	@Test
	void confirmarDosVecesElMismoPagoDePlanCreaUnaSolaSuscripcion() {
		Membresia plan = Datos.membresia();
		Pago pago = Datos.conId(new Pago(cliente, null, plan, ConceptoPago.MEMBRESIA, plan.getPrecio()), 3L);
		when(pagoRepository.findByIdParaActualizar(3L)).thenReturn(Optional.of(pago));

		pagoService.confirmarPorPasarela(3L, "MP-1");
		pagoService.confirmarPorPasarela(3L, "MP-1");

		verify(suscripcionUsuarioRepository, times(1)).save(any(SuscripcionUsuario.class));
	}

	/** Si ya hay un plan vigente, el pagado arranca cuando ese termina: no se pisan. */
	@Test
	void unPlanPagadoConOtroVigenteArrancaCuandoTerminaElVigente() {
		Membresia plan = Datos.membresia();
		Instant finVigente = Instant.now().plus(Duration.ofHours(10));
		SuscripcionUsuario vigente = new SuscripcionUsuario(cliente, plan, Instant.now(), finVigente);
		Pago pago = Datos.conId(new Pago(cliente, null, plan, ConceptoPago.MEMBRESIA, plan.getPrecio()), 3L);
		when(pagoRepository.findByIdParaActualizar(3L)).thenReturn(Optional.of(pago));
		when(suscripcionUsuarioRepository.findByUsuarioIdAndEstadoAndFechaFinAfter(eq(10L),
				eq(EstadoSuscripcion.ACTIVA), any())).thenReturn(Optional.of(vigente));

		pagoService.confirmarPorPasarela(3L, "MP-1");

		ArgumentCaptor<SuscripcionUsuario> nueva = ArgumentCaptor.forClass(SuscripcionUsuario.class);
		verify(suscripcionUsuarioRepository).save(nueva.capture());
		assertThat(nueva.getValue().getFechaInicio()).isEqualTo(finVigente);
		assertThat(nueva.getValue().getFechaFin()).isEqualTo(finVigente.plus(Duration.ofDays(1)));
	}

	@Test
	void unPagoYaPagadoNoSeAnula() {
		Pago pago = new Pago(cliente, null, null, ConceptoPago.TIEMPO_EXTRA, BigDecimal.TEN);
		pago.confirmar("REF");

		assertThatThrownBy(pago::anular).isInstanceOf(IllegalStateException.class);
		assertThat(pago.getEstado()).isEqualTo(EstadoPago.PAGADO);
	}

	@Test
	void unPagoRechazadoNoSePuedeConfirmar() {
		Pago pago = pendiente();
		pago.rechazar();

		assertThatThrownBy(() -> pagoService.confirmar(cliente, 3L, "REF")).hasMessageContaining("rechazado");
		assertThat(pago.getEstado()).isEqualTo(EstadoPago.RECHAZADO);
	}

	@Test
	void unPagoReembolsadoNoVuelveAPagado() {
		Pago pago = pendiente();
		pago.confirmar("REF");
		pago.reembolsar("se arrepintio", null);

		assertThatThrownBy(() -> pagoService.confirmarPorPasarela(3L, "REF")).hasMessageContaining("reembolsado");
		assertThat(pago.getEstado()).isEqualTo(EstadoPago.REEMBOLSADO);
	}

	@Test
	void rechazarUnPagoPendienteLoCierra() {
		Pago pago = pendiente();

		assertThat(pagoService.rechazar(cliente, 3L).estado()).isEqualTo(EstadoPago.RECHAZADO);
		assertThat(pago.getFechaResolucion()).isNotNull();
	}

	@Test
	void unPagoYaCobradoNoSePuedeRechazar() {
		Pago pago = pendiente();
		pago.confirmar("REF");

		assertThatThrownBy(() -> pagoService.rechazar(cliente, 3L)).hasMessageContaining("ya fue confirmado");
		assertThat(pago.getEstado()).isEqualTo(EstadoPago.PAGADO);
	}

	@Test
	void nadieOperaSobreElPagoDeOtroSalvoUnAdmin() {
		pendiente();

		assertThatThrownBy(() -> pagoService.confirmar(Datos.cliente(11L), 3L, "REF"))
				.hasMessageContaining("pago de otro usuario");
		assertThat(pagoService.rechazar(Datos.admin(99L), 3L).estado()).isEqualTo(EstadoPago.RECHAZADO);
	}

	/**
	 * D-28 (HU-05.3): si a un cliente el pago de otro le diera 403 y uno inexistente 404, podria
	 * ir probando ids y saber cuales existen. Tiene que recibir exactamente la misma respuesta.
	 */
	@Test
	void aUnClienteUnPagoInexistenteLeRespondeLoMismoQueUnoAjeno() {
		Pago deOtro = Datos.conId(new Pago(cliente, null, null, ConceptoPago.TIEMPO_EXTRA, BigDecimal.TEN), 3L);
		when(pagoRepository.findById(3L)).thenReturn(Optional.of(deOtro));
		when(pagoRepository.findById(8L)).thenReturn(Optional.empty());
		when(pagoRepository.findByIdParaActualizar(8L)).thenReturn(Optional.empty());
		Usuario otro = Datos.cliente(11L);

		ResponseStatusException ajeno = rechazo(() -> pagoService.obtener(otro, 3L));
		assertThat(ajeno.getStatusCode().value()).isEqualTo(403);

		for (ThrowingCallable inexistente : List.<ThrowingCallable>of(
				() -> pagoService.obtener(otro, 8L),
				() -> pagoService.confirmar(otro, 8L, "REF"),
				() -> pagoService.rechazar(otro, 8L))) {
			ResponseStatusException e = rechazo(inexistente);
			assertThat(e.getStatusCode()).isEqualTo(ajeno.getStatusCode());
			assertThat(e.getReason()).isEqualTo(ajeno.getReason());
		}
	}

	/** El admin puede ver cualquier pago: no hay nada que ocultarle, y un 404 le dice que el id esta mal. */
	@Test
	void aUnAdminUnPagoInexistenteLeDa404() {
		when(pagoRepository.findById(8L)).thenReturn(Optional.empty());

		assertThat(rechazo(() -> pagoService.obtener(Datos.admin(99L), 8L)).getStatusCode().value()).isEqualTo(404);
	}

	@Test
	void laPasarelaConfirmandoUnPagoInexistenteRecibe404() {
		when(pagoRepository.findByIdParaActualizar(8L)).thenReturn(Optional.empty());

		assertThat(rechazo(() -> pagoService.confirmarPorPasarela(8L, "MP")).getStatusCode().value()).isEqualTo(404);
	}

	private static ResponseStatusException rechazo(ThrowingCallable llamada) {
		Throwable t = catchThrowable(llamada);
		assertThat(t).isInstanceOf(ResponseStatusException.class);
		return (ResponseStatusException) t;
	}

	private Pago pendiente() {
		Pago pago = Datos.conId(new Pago(cliente, null, Datos.membresia(), ConceptoPago.MEMBRESIA, BigDecimal.TEN), 3L);
		when(pagoRepository.findByIdParaActualizar(3L)).thenReturn(Optional.of(pago));
		return pago;
	}
}

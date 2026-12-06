package com.mediconecta.modulos.membresia.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.membresia.dto.HistorialPrecioResponse;
import com.mediconecta.modulos.membresia.dto.MembresiaRequest;
import com.mediconecta.modulos.membresia.dto.MembresiaResponse;
import com.mediconecta.modulos.membresia.entity.HistorialPrecioMembresia;
import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.entity.TipoMembresia;
import com.mediconecta.modulos.membresia.repository.HistorialPrecioMembresiaRepository;
import com.mediconecta.modulos.membresia.repository.MembresiaRepository;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.testutil.Datos;

/** ABM de planes: lo importante es que todo cambio de precio quede en el historial y en la auditoria. */
@ExtendWith(MockitoExtension.class)
class MembresiaServiceTest {

	private static final long ADMIN = 99L;

	@Mock
	private MembresiaRepository membresiaRepository;
	@Mock
	private HistorialPrecioMembresiaRepository historialRepository;
	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private AuditoriaService auditoriaService;

	private MembresiaService service;
	/** Plan id 1: "Pase diario", $1000, $10 el minuto extra, 30 minutos, 5 viajes por dia. */
	private Membresia diario;

	@BeforeEach
	void setUp() {
		service = new MembresiaService(membresiaRepository, historialRepository, usuarioRepository, auditoriaService);
		diario = Datos.membresia();
	}

	private static MembresiaRequest request(String nombre, String precio, String tarifa, Boolean promocional,
			Instant promoHasta) {
		return new MembresiaRequest(nombre, TipoMembresia.SEMANAL, 45, new BigDecimal(precio), new BigDecimal(tarifa), 8,
				15, "  Beneficios del plan  ", promocional, promoHasta);
	}

	private void existeDiario() {
		when(membresiaRepository.findById(1L)).thenReturn(Optional.of(diario));
	}

	private void conAdmin() {
		when(usuarioRepository.findById(ADMIN)).thenReturn(Optional.of(Datos.admin(ADMIN)));
	}

	private HistorialPrecioMembresia historialGuardado() {
		ArgumentCaptor<HistorialPrecioMembresia> captor = ArgumentCaptor.forClass(HistorialPrecioMembresia.class);
		verify(historialRepository).save(captor.capture());
		return captor.getValue();
	}

	private static void assert404(ThrowingCallable accion) {
		assertThatThrownBy(accion)
				.isInstanceOf(ResponseStatusException.class)
				.hasMessageContaining("membresia no encontrada")
				.satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	// ------------------------------------------------------------------ crear

	@Test
	void crearGuardaElPlanSuPrimerPrecioEnElHistorialYLoAudita() {
		conAdmin();
		when(membresiaRepository.save(any(Membresia.class))).thenAnswer(inv -> Datos.conId(inv.getArgument(0), 7L));

		MembresiaResponse creado = service.crear(ADMIN, request("Semanal", "5000", "12", null, null));

		assertThat(creado.id()).isEqualTo(7L);
		assertThat(creado.nombre()).isEqualTo("Semanal");
		assertThat(creado.tipo()).isEqualTo(TipoMembresia.SEMANAL);
		assertThat(creado.duracionDias()).isEqualTo(7);
		assertThat(creado.tiempoPermitidoMinutos()).isEqualTo(45);
		assertThat(creado.precio()).isEqualByComparingTo("5000");
		assertThat(creado.tarifaMinutoExtra()).isEqualByComparingTo("12");
		assertThat(creado.viajesPorDia()).isEqualTo(8);
		assertThat(creado.tiempoEsperaMinutos()).isEqualTo(15);
		assertThat(creado.descripcion()).isEqualTo("Beneficios del plan");
		assertThat(creado.activa()).isTrue();
		// promocional null cuenta como "no promocional".
		assertThat(creado.promocional()).isFalse();

		HistorialPrecioMembresia alta = historialGuardado();
		assertThat(alta.getMembresia().getId()).isEqualTo(7L);
		assertThat(alta.getPrecioAnterior()).isNull();
		assertThat(alta.getPrecioNuevo()).isEqualByComparingTo("5000");
		assertThat(alta.getTarifaAnterior()).isNull();
		assertThat(alta.getTarifaNueva()).isEqualByComparingTo("12");
		assertThat(alta.getAdminEmail()).isEqualTo("ana99@ejemplo.com");
		verify(auditoriaService).registrar(ADMIN, "CREAR_PLAN", "PLAN", 7L, "Plan \"Semanal\" a $5000");
	}

	@Test
	void unPlanPromocionalGuardaSuFechaLimite() {
		conAdmin();
		when(membresiaRepository.save(any(Membresia.class))).thenAnswer(inv -> Datos.conId(inv.getArgument(0), 8L));
		Instant hasta = Instant.now().plus(10, ChronoUnit.DAYS);

		MembresiaResponse creado = service.crear(ADMIN, request("Promo", "100", "1", true, hasta));

		assertThat(creado.promocional()).isTrue();
		assertThat(creado.promoHasta()).isEqualTo(hasta);
		assertThat(creado.promoVencida()).isFalse();
	}

	/** Si el admin ya no existe, el historial queda igual pero sin email. */
	@Test
	void sinAdminEnLaBaseElHistorialQuedaSinEmail() {
		when(usuarioRepository.findById(ADMIN)).thenReturn(Optional.empty());
		when(membresiaRepository.save(any(Membresia.class))).thenAnswer(inv -> Datos.conId(inv.getArgument(0), 7L));

		service.crear(ADMIN, request("Semanal", "5000", "12", false, null));

		assertThat(historialGuardado().getAdminEmail()).isNull();
	}

	// ------------------------------------------------------------------ actualizar

	/**
	 * Solo un cambio de precio o de tarifa extra deja fila en el historial (alcanza con que cambie
	 * uno de los dos). Se compara por valor: 1000 y 1000.00 son el mismo precio.
	 */
	@ParameterizedTest(name = "precio {0}, tarifa {1} -> historial: {2}")
	@CsvSource({
			"1200,    10,    true",
			"1000,    15,    true",
			"1200,    15,    true",
			"1000,    10,    false",
			"1000.00, 10.00, false" })
	void soloUnCambioDePrecioOTarifaQuedaEnElHistorial(String precio, String tarifa, boolean dejaHistorial) {
		existeDiario();
		if (dejaHistorial) {
			conAdmin();
		}

		MembresiaResponse editado = service.actualizar(ADMIN, 1L, request("Pase diario", precio, tarifa, false, null));

		assertThat(editado.precio()).isEqualByComparingTo(precio);
		assertThat(editado.tarifaMinutoExtra()).isEqualByComparingTo(tarifa);
		if (dejaHistorial) {
			HistorialPrecioMembresia cambio = historialGuardado();
			assertThat(cambio.getPrecioAnterior()).isEqualByComparingTo("1000");
			assertThat(cambio.getPrecioNuevo()).isEqualByComparingTo(precio);
			assertThat(cambio.getTarifaAnterior()).isEqualByComparingTo("10");
			assertThat(cambio.getTarifaNueva()).isEqualByComparingTo(tarifa);
			assertThat(cambio.getAdminEmail()).isEqualTo("ana99@ejemplo.com");
		} else {
			verify(historialRepository, never()).save(any());
		}
	}

	@Test
	void laAuditoriaDeUnCambioDePrecioDiceCuantoEraYCuantoEs() {
		existeDiario();
		conAdmin();

		service.actualizar(ADMIN, 1L, request("Diario plus", "1200", "15", false, null));

		verify(auditoriaService).registrar(ADMIN, "EDITAR_PLAN", "PLAN", 1L,
				"Plan \"Pase diario\" editado: precio $1000 → $1200, minuto extra $10 → $15");
	}

	@Test
	void sinCambioDePrecioLaAuditoriaSoloDiceEditado() {
		existeDiario();

		service.actualizar(ADMIN, 1L, request("Diario plus", "1000", "10", false, null));

		verify(auditoriaService).registrar(ADMIN, "EDITAR_PLAN", "PLAN", 1L, "Plan \"Pase diario\" editado");
		assertThat(diario.getNombre()).isEqualTo("Diario plus");
		assertThat(diario.getTiempoPermitidoMinutos()).isEqualTo(45);
		assertThat(diario.getViajesPorDia()).isEqualTo(8);
		assertThat(diario.getTiempoEsperaMinutos()).isEqualTo(15);
	}

	@Test
	void dejarDeSerPromocionalBorraLaFechaLimite() {
		diario.configurarOferta(null, true, Instant.now().plus(5, ChronoUnit.DAYS));
		existeDiario();

		MembresiaResponse editado = service.actualizar(ADMIN, 1L, request("Pase diario", "1000", "10", null, null));

		assertThat(editado.promocional()).isFalse();
		assertThat(editado.promoHasta()).isNull();
	}

	@Test
	void actualizarUnPlanInexistenteDa404() {
		when(membresiaRepository.findById(5L)).thenReturn(Optional.empty());

		assert404(() -> service.actualizar(ADMIN, 5L, request("X", "1", "1", false, null)));
		verify(auditoriaService, never()).registrar(anyLong(), anyString(), anyString(), anyLong(), anyString());
	}

	// ------------------------------------------------------------------ consultas

	@Test
	void listarYObtenerDevuelvenLosPlanes() {
		Membresia mensual = Datos.conId(new Membresia("Mensual", TipoMembresia.MENSUAL, 60, new BigDecimal("15000"),
				BigDecimal.ONE, 20, 0), 3L);
		when(membresiaRepository.findAll()).thenReturn(List.of(diario, mensual));
		existeDiario();

		assertThat(service.listar()).extracting(MembresiaResponse::nombre).containsExactly("Pase diario", "Mensual");
		assertThat(service.listar().get(1).duracionDias()).isEqualTo(30);
		assertThat(service.obtenerPorId(1L).precio()).isEqualByComparingTo("1000");
	}

	@Test
	void obtenerUnPlanInexistenteDa404() {
		when(membresiaRepository.findById(5L)).thenReturn(Optional.empty());

		assert404(() -> service.obtenerPorId(5L));
	}

	@Test
	void elHistorialDePreciosSeDevuelveComoLoOrdenaLaBase() {
		existeDiario();
		HistorialPrecioMembresia cambio = Datos.conId(new HistorialPrecioMembresia(diario, new BigDecimal("1000"),
				new BigDecimal("1200"), BigDecimal.TEN, BigDecimal.TEN, "ana@ejemplo.com"), 2L);
		HistorialPrecioMembresia alta = Datos.conId(new HistorialPrecioMembresia(diario, null, new BigDecimal("1000"),
				null, BigDecimal.TEN, "ana@ejemplo.com"), 1L);
		when(historialRepository.findByMembresiaIdOrderByFechaDescIdDesc(1L)).thenReturn(List.of(cambio, alta));

		List<HistorialPrecioResponse> historial = service.historialPrecios(1L);

		assertThat(historial).extracting(HistorialPrecioResponse::id).containsExactly(2L, 1L);
		assertThat(historial.get(0).precioAnterior()).isEqualByComparingTo("1000");
		assertThat(historial.get(0).precioNuevo()).isEqualByComparingTo("1200");
		assertThat(historial.get(1).precioAnterior()).isNull();
	}

	@Test
	void elHistorialDeUnPlanInexistenteDa404SinConsultarElHistorial() {
		when(membresiaRepository.findById(5L)).thenReturn(Optional.empty());

		assert404(() -> service.historialPrecios(5L));
		verify(historialRepository, never()).findByMembresiaIdOrderByFechaDescIdDesc(any());
	}

	// ------------------------------------------------------------------ desactivar / reactivar

	@Test
	void desactivarYReactivarUnPlanQuedaAuditado() {
		existeDiario();

		service.desactivar(ADMIN, 1L);
		assertThat(diario.isActiva()).isFalse();
		assertThat(diario.disponible()).isFalse();
		verify(auditoriaService).registrar(ADMIN, "DESACTIVAR_PLAN", "PLAN", 1L, "Plan \"Pase diario\" desactivado");

		service.reactivar(ADMIN, 1L);
		assertThat(diario.isActiva()).isTrue();
		verify(auditoriaService).registrar(ADMIN, "REACTIVAR_PLAN", "PLAN", 1L, "Plan \"Pase diario\" reactivado");
	}

	@Test
	void desactivarOReactivarUnPlanInexistenteDa404() {
		when(membresiaRepository.findById(5L)).thenReturn(Optional.empty());

		assert404(() -> service.desactivar(ADMIN, 5L));
		assert404(() -> service.reactivar(ADMIN, 5L));
		verify(auditoriaService, never()).registrar(anyLong(), anyString(), anyString(), anyLong(), anyString());
	}
}

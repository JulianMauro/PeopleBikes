package com.mediconecta.modulos.mantenimiento.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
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
import com.mediconecta.modulos.estacion.entity.Estacion;
import com.mediconecta.modulos.estacion.entity.EstadoDock;
import com.mediconecta.modulos.flota.entity.Bicicleta;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.mantenimiento.dto.AbrirOrdenRequest;
import com.mediconecta.modulos.mantenimiento.dto.CerrarOrdenRequest;
import com.mediconecta.modulos.mantenimiento.dto.OrdenReparacionResponse;
import com.mediconecta.modulos.mantenimiento.dto.ServicePendienteResponse;
import com.mediconecta.modulos.mantenimiento.entity.EstadoOrden;
import com.mediconecta.modulos.mantenimiento.entity.OrdenReparacion;
import com.mediconecta.modulos.mantenimiento.entity.TipoOrden;
import com.mediconecta.modulos.mantenimiento.repository.OrdenReparacionRepository;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.testutil.Datos;

/**
 * Unit test del taller: abrir y cerrar ordenes de reparacion mueve la bici (dock -> almacen,
 * EN_REPARACION -> DESACTIVADA), y el service preventivo sale cada N viajes (N = 50 aca).
 */
@ExtendWith(MockitoExtension.class)
class MantenimientoServiceTest {

	private static final long ADMIN = 99L;
	private static final long VIAJES_POR_SERVICE = 50L;

	@Mock
	private OrdenReparacionRepository ordenRepository;
	@Mock
	private BicicletaRepository bicicletaRepository;
	@Mock
	private AlmacenRepository almacenRepository;
	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private AuditoriaService auditoriaService;

	private MantenimientoService service;

	private Usuario admin;
	private Almacen taller;
	private Estacion estacion;

	@BeforeEach
	void setUp() {
		service = new MantenimientoService(ordenRepository, bicicletaRepository, almacenRepository, usuarioRepository,
				auditoriaService, VIAJES_POR_SERVICE);
		admin = Datos.admin(ADMIN);
		taller = Datos.conId(new Almacen("Taller Central", "Calle 1", 50), 9L);
		estacion = Datos.conId(new Estacion("Plaza Italia", "Av. Santa Fe 1", -34.58, -58.42, 10), 1L);
	}

	// ---------------------------------------------------------------- abrir

	@Test
	void abrirSinElAdminEnLaBaseFalla() {
		when(usuarioRepository.findById(ADMIN)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.abrir(ADMIN, pedido(11L, 9L)))
				.isInstanceOf(IllegalStateException.class);

		verifyNoInteractions(bicicletaRepository, ordenRepository);
	}

	@Test
	void abrirParaUnaBiciInexistenteDevuelve404() {
		adminExiste();
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.empty());

		assertStatus(() -> service.abrir(ADMIN, pedido(11L, 9L)), HttpStatus.NOT_FOUND, "bicicleta no encontrada");

		verify(ordenRepository, never()).save(any());
	}

	@Test
	void abrirParaUnaBiciEnViajeDevuelve409() {
		adminExiste();
		Bicicleta enViaje = biciEnDock(11L, dock(101L));
		enViaje.retirarDeAnclaje();
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(enViaje));

		assertStatus(() -> service.abrir(ADMIN, pedido(11L, 9L)), HttpStatus.CONFLICT, "esta en un viaje");

		assertThat(enViaje.getEstado()).isEqualTo(EstadoBicicleta.EN_VIAJE);
		verify(ordenRepository, never()).save(any());
	}

	@Test
	void abrirConUnaOrdenYaAbiertaDevuelve409YNoMueveLaBici() {
		adminExiste();
		Anclaje dock = dock(101L);
		Bicicleta bici = biciEnDock(11L, dock);
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(bici));
		when(ordenRepository.existsByBicicletaIdAndEstado(11L, EstadoOrden.ABIERTA)).thenReturn(true);

		assertStatus(() -> service.abrir(ADMIN, pedido(11L, 9L)), HttpStatus.CONFLICT, "ya tiene una orden abierta");

		assertThat(bici.getAnclaje()).isSameAs(dock);
		assertThat(dock.getEstado()).isEqualTo(EstadoDock.OCUPADO);
		verify(ordenRepository, never()).save(any());
	}

	@Test
	void abrirParaUnaBiciEnEstacionSinDecirAQueAlmacenVaDevuelve400() {
		adminExiste();
		Anclaje dock = dock(101L);
		Bicicleta bici = biciEnDock(11L, dock);
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(bici));

		assertStatus(() -> service.abrir(ADMIN, pedido(11L, null)), HttpStatus.BAD_REQUEST,
				"indicá a qué almacén se lleva");

		assertThat(bici.getAnclaje()).isSameAs(dock);
		assertThat(dock.getEstado()).isEqualTo(EstadoDock.OCUPADO);
		verify(ordenRepository, never()).save(any());
	}

	@Test
	void abrirParaUnaBiciEnEstacionConUnAlmacenInexistenteDevuelve404() {
		adminExiste();
		Anclaje dock = dock(101L);
		Bicicleta bici = biciEnDock(11L, dock);
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(bici));
		when(almacenRepository.findById(9L)).thenReturn(Optional.empty());

		assertStatus(() -> service.abrir(ADMIN, pedido(11L, 9L)), HttpStatus.NOT_FOUND, "almacen no encontrado");

		assertThat(dock.getEstado()).isEqualTo(EstadoDock.OCUPADO);
	}

	@Test
	void abrirParaUnaBiciEnEstacionLiberaElDockYLaLlevaAlTallerEnReparacion() {
		adminExiste();
		ordenSeGuarda();
		Anclaje dock = dock(101L);
		Bicicleta bici = biciEnDock(11L, dock);
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(bici));
		when(almacenRepository.findById(9L)).thenReturn(Optional.of(taller));

		OrdenReparacionResponse response = service.abrir(ADMIN,
				new AbrirOrdenRequest(11L, 9L, TipoOrden.CORRECTIVO, "  rueda pinchada  "));

		assertThat(dock.getEstado()).isEqualTo(EstadoDock.LIBRE);
		assertThat(bici.getAnclaje()).isNull();
		assertThat(bici.getAlmacen()).isSameAs(taller);
		assertThat(bici.getEstado()).isEqualTo(EstadoBicicleta.EN_REPARACION);

		ArgumentCaptor<OrdenReparacion> guardada = ArgumentCaptor.forClass(OrdenReparacion.class);
		verify(ordenRepository).save(guardada.capture());
		assertThat(guardada.getValue().getBicicleta()).isSameAs(bici);
		assertThat(guardada.getValue().getAbiertaPor()).isSameAs(admin);
		assertThat(guardada.getValue().getMotivo()).isEqualTo("rueda pinchada");

		assertThat(response.id()).isEqualTo(300L);
		assertThat(response.bicicletaId()).isEqualTo(11L);
		assertThat(response.bicicletaCodigo()).isEqualTo("PB-11");
		assertThat(response.tipo()).isEqualTo(TipoOrden.CORRECTIVO);
		assertThat(response.estado()).isEqualTo(EstadoOrden.ABIERTA);
		assertThat(response.motivo()).isEqualTo("rueda pinchada");
		assertThat(response.abiertaPor()).isEqualTo(admin.getEmail());
		assertThat(response.cerradaPor()).isNull();
		assertThat(response.fechaCierre()).isNull();
		verify(auditoriaService).registrar(ADMIN, "ABRIR_ORDEN", "BICICLETA", 11L,
				"Orden #300 (CORRECTIVO) para PB-11 en Taller Central", "  rueda pinchada  ");
	}

	/** Si la bici ya esta en un almacen se repara ahi: el almacen del pedido se ignora. */
	@ParameterizedTest
	@EnumSource(value = EstadoBicicleta.class, names = { "DESACTIVADA", "EN_REPARACION" })
	void abrirParaUnaBiciQueYaEstaEnUnAlmacenLaDejaAhi(EstadoBicicleta estadoActual) {
		adminExiste();
		ordenSeGuarda();
		Bicicleta bici = Datos.conId(new Bicicleta("PB-12", taller), 12L);
		bici.moverAAlmacen(taller, estadoActual);
		when(bicicletaRepository.findById(12L)).thenReturn(Optional.of(bici));

		OrdenReparacionResponse response = service.abrir(ADMIN,
				new AbrirOrdenRequest(12L, 77L, TipoOrden.PREVENTIVO, "service de los 50 viajes"));

		assertThat(bici.getAlmacen()).isSameAs(taller);
		assertThat(bici.getEstado()).isEqualTo(EstadoBicicleta.EN_REPARACION);
		assertThat(response.tipo()).isEqualTo(TipoOrden.PREVENTIVO);
		verifyNoInteractions(almacenRepository);
		verify(auditoriaService).registrar(eq(ADMIN), eq("ABRIR_ORDEN"), eq("BICICLETA"), eq(12L),
				eq("Orden #300 (PREVENTIVO) para PB-12 en Taller Central"), eq("service de los 50 viajes"));
	}

	/**
	 * Bici "perdida": DISPONIBLE pero sin dock ni almacen (la inconsistencia que muestra el tablero
	 * de operacion). No hay a donde dejarla, asi que hay que decir a que almacen va.
	 */
	@Test
	void abrirParaUnaBiciSinUbicacionSinDecirAQueAlmacenVaDevuelve400() {
		adminExiste();
		Bicicleta perdida = biciSinUbicacion(13L);
		when(bicicletaRepository.findById(13L)).thenReturn(Optional.of(perdida));

		assertStatus(() -> service.abrir(ADMIN, pedido(13L, null)), HttpStatus.BAD_REQUEST,
				"indicá a qué almacén se lleva");

		assertThat(perdida.getEstado()).isEqualTo(EstadoBicicleta.DISPONIBLE);
		verify(ordenRepository, never()).save(any());
		verifyNoInteractions(auditoriaService);
	}

	@Test
	void abrirParaUnaBiciSinUbicacionLaLlevaAlAlmacenIndicado() {
		adminExiste();
		ordenSeGuarda();
		Bicicleta perdida = biciSinUbicacion(13L);
		when(bicicletaRepository.findById(13L)).thenReturn(Optional.of(perdida));
		when(almacenRepository.findById(9L)).thenReturn(Optional.of(taller));

		service.abrir(ADMIN, pedido(13L, 9L));

		assertThat(perdida.getAlmacen()).isSameAs(taller);
		assertThat(perdida.getEstado()).isEqualTo(EstadoBicicleta.EN_REPARACION);
		verify(auditoriaService).registrar(ADMIN, "ABRIR_ORDEN", "BICICLETA", 13L,
				"Orden #300 (CORRECTIVO) para PB-13 en Taller Central", "freno roto");
	}

	// ---------------------------------------------------------------- cerrar

	@Test
	void cerrarSinElAdminEnLaBaseFalla() {
		when(usuarioRepository.findById(ADMIN)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.cerrar(ADMIN, 300L, new CerrarOrdenRequest("listo", null)))
				.isInstanceOf(IllegalStateException.class);

		verifyNoInteractions(ordenRepository);
	}

	@Test
	void cerrarUnaOrdenInexistenteDevuelve404() {
		adminExiste();
		when(ordenRepository.findById(300L)).thenReturn(Optional.empty());

		assertStatus(() -> service.cerrar(ADMIN, 300L, new CerrarOrdenRequest("listo", null)), HttpStatus.NOT_FOUND,
				"orden no encontrada");
	}

	@Test
	void cerrarUnaOrdenYaCerradaDevuelve409() {
		adminExiste();
		Bicicleta bici = biciEnTaller(11L);
		OrdenReparacion orden = orden(300L, bici);
		orden.cerrar(admin, "ya estaba", BigDecimal.ONE);
		when(ordenRepository.findById(300L)).thenReturn(Optional.of(orden));

		assertStatus(() -> service.cerrar(ADMIN, 300L, new CerrarOrdenRequest("otra vez", null)), HttpStatus.CONFLICT,
				"la orden ya esta cerrada");

		assertThat(orden.getResolucion()).isEqualTo("ya estaba");
		verifyNoInteractions(auditoriaService);
	}

	@Test
	void cerrarDejaLaBiciDesactivadaEnElMismoAlmacenYGuardaResolucionYCosto() {
		adminExiste();
		Bicicleta bici = biciEnTaller(11L);
		Instant entroAlTaller = bici.getUbicacionDesde();
		OrdenReparacion orden = orden(300L, bici);
		when(ordenRepository.findById(300L)).thenReturn(Optional.of(orden));

		OrdenReparacionResponse response = service.cerrar(ADMIN, 300L,
				new CerrarOrdenRequest("  cambio de camara  ", new BigDecimal("1500.50")));

		assertThat(bici.getEstado()).isEqualTo(EstadoBicicleta.DESACTIVADA);
		assertThat(bici.getAlmacen()).isSameAs(taller);
		// Cambiar solo el estado dentro del mismo almacen no reinicia "desde cuando esta ahi".
		assertThat(bici.getUbicacionDesde()).isEqualTo(entroAlTaller);

		assertThat(response.estado()).isEqualTo(EstadoOrden.CERRADA);
		assertThat(response.resolucion()).isEqualTo("cambio de camara");
		assertThat(response.costo()).isEqualByComparingTo("1500.50");
		assertThat(response.cerradaPor()).isEqualTo(admin.getEmail());
		assertThat(response.fechaCierre()).isNotNull();
		verify(auditoriaService).registrar(ADMIN, "CERRAR_ORDEN", "BICICLETA", 11L, "Orden #300 cerrada para PB-11",
				"  cambio de camara  ");
	}

	@Test
	void cerrarConLaBiciYaDesactivadaAManoLaDejaComoEsta() {
		adminExiste();
		Bicicleta bici = biciEnTaller(11L);
		OrdenReparacion orden = orden(300L, bici);
		bici.moverAAlmacen(taller, EstadoBicicleta.DESACTIVADA); // un admin le cambio el estado en el almacen
		when(ordenRepository.findById(300L)).thenReturn(Optional.of(orden));

		OrdenReparacionResponse response = service.cerrar(ADMIN, 300L, new CerrarOrdenRequest("listo", null));

		assertThat(bici.getAlmacen()).isSameAs(taller);
		assertThat(bici.getEstado()).isEqualTo(EstadoBicicleta.DESACTIVADA);
		assertThat(response.estado()).isEqualTo(EstadoOrden.CERRADA);
	}

	@Test
	void cerrarNoTocaUnaBiciQueYaSalioDelTaller() {
		adminExiste();
		Bicicleta bici = biciEnTaller(11L);
		OrdenReparacion orden = orden(300L, bici);
		Anclaje dock = dock(101L);
		bici.anclarEn(dock); // alguien la desplego con un movimiento antes de cerrar la orden
		dock.ocupar();
		when(ordenRepository.findById(300L)).thenReturn(Optional.of(orden));

		OrdenReparacionResponse response = service.cerrar(ADMIN, 300L, new CerrarOrdenRequest("listo", null));

		assertThat(bici.getAnclaje()).isSameAs(dock);
		assertThat(bici.getAlmacen()).isNull();
		assertThat(bici.getEstado()).isEqualTo(EstadoBicicleta.DISPONIBLE);
		assertThat(response.estado()).isEqualTo(EstadoOrden.CERRADA);
		assertThat(response.costo()).isNull();
	}

	// ---------------------------------------------------------------- listar e historial

	@ParameterizedTest
	@NullSource
	@EnumSource(EstadoOrden.class)
	void listarPasaElFiltroAlRepositorioYMapeaLasOrdenes(EstadoOrden filtro) {
		OrdenReparacion orden = orden(300L, biciEnTaller(11L));
		when(ordenRepository.listar(filtro)).thenReturn(List.of(orden));

		List<OrdenReparacionResponse> lista = service.listar(filtro);

		assertThat(lista).singleElement().satisfies(o -> {
			assertThat(o.id()).isEqualTo(300L);
			assertThat(o.bicicletaCodigo()).isEqualTo("PB-11");
		});
	}

	@Test
	void historialDeUnaBiciInexistenteDevuelve404() {
		when(bicicletaRepository.existsById(11L)).thenReturn(false);

		assertStatus(() -> service.historial(11L), HttpStatus.NOT_FOUND, "bicicleta no encontrada");

		verifyNoInteractions(ordenRepository);
	}

	@Test
	void historialDevuelveLasOrdenesDeLaBiciEnElOrdenDelRepositorio() {
		Bicicleta bici = biciEnTaller(11L);
		OrdenReparacion vieja = orden(300L, bici);
		vieja.cerrar(admin, "frenos", BigDecimal.TEN);
		OrdenReparacion nueva = orden(301L, bici);
		when(bicicletaRepository.existsById(11L)).thenReturn(true);
		when(ordenRepository.findByBicicletaIdOrderByFechaAperturaDesc(11L)).thenReturn(List.of(nueva, vieja));

		assertThat(service.historial(11L))
				.extracting(OrdenReparacionResponse::id, OrdenReparacionResponse::estado)
				.containsExactly(
						tuple(301L, EstadoOrden.ABIERTA),
						tuple(300L, EstadoOrden.CERRADA));
	}

	@Test
	void historialDeUnaBiciSinOrdenesEsVacio() {
		when(bicicletaRepository.existsById(11L)).thenReturn(true);
		when(ordenRepository.findByBicicletaIdOrderByFechaAperturaDesc(11L)).thenReturn(List.of());

		assertThat(service.historial(11L)).isEmpty();
	}

	// ---------------------------------------------------------------- service preventivo

	/** Umbral de 50 viajes: con 49 todavia no toca, con 50 ya si (limite del ">="). */
	@ParameterizedTest
	@CsvSource({ "0, false", "49, false", "50, true", "51, true", "120, true" })
	void serviceVencidosIncluyeLaBiciRecienAlLlegarAlUmbral(long viajes, boolean vencido) {
		Bicicleta bici = biciEnDock(11L, dock(101L));
		when(ordenRepository.ultimoCierrePorBicicleta()).thenReturn(List.of());
		when(bicicletaRepository.findAll()).thenReturn(List.of(bici));
		when(ordenRepository.existsByBicicletaIdAndEstado(11L, EstadoOrden.ABIERTA)).thenReturn(false);
		when(ordenRepository.contarViajesTerminados(11L, Instant.EPOCH)).thenReturn(viajes);

		List<ServicePendienteResponse> vencidos = service.serviceVencidos();

		if (vencido) {
			assertThat(vencidos).containsExactly(new ServicePendienteResponse(11L, "PB-11", EstadoBicicleta.DISPONIBLE,
					viajes, VIAJES_POR_SERVICE, null));
		} else {
			assertThat(vencidos).isEmpty();
		}
	}

	@Test
	void serviceVencidosCuentaLosViajesDesdeElUltimoServiceCerrado() {
		Instant ultimoService = Instant.now().minus(Duration.ofDays(20));
		Bicicleta conService = biciEnDock(11L, dock(101L));
		Bicicleta sinService = biciEnDock(12L, dock(102L));
		when(ordenRepository.ultimoCierrePorBicicleta()).thenReturn(List.<Object[]>of(new Object[] { 11L, ultimoService }));
		when(bicicletaRepository.findAll()).thenReturn(List.of(conService, sinService));
		when(ordenRepository.existsByBicicletaIdAndEstado(anyLong(), eq(EstadoOrden.ABIERTA))).thenReturn(false);
		when(ordenRepository.contarViajesTerminados(11L, ultimoService)).thenReturn(60L);
		when(ordenRepository.contarViajesTerminados(12L, Instant.EPOCH)).thenReturn(55L);

		assertThat(service.serviceVencidos()).containsExactly(
				new ServicePendienteResponse(11L, "PB-11", EstadoBicicleta.DISPONIBLE, 60L, 50L, ultimoService),
				new ServicePendienteResponse(12L, "PB-12", EstadoBicicleta.DISPONIBLE, 55L, 50L, null));
	}

	@Test
	void serviceVencidosNoIncluyeBicisQueYaEstanEnElTaller() {
		Bicicleta enTaller = biciEnTaller(11L);
		when(ordenRepository.ultimoCierrePorBicicleta()).thenReturn(List.of());
		when(bicicletaRepository.findAll()).thenReturn(List.of(enTaller));
		when(ordenRepository.existsByBicicletaIdAndEstado(11L, EstadoOrden.ABIERTA)).thenReturn(true);

		assertThat(service.serviceVencidos()).isEmpty();

		verify(ordenRepository, never()).contarViajesTerminados(anyLong(), any());
	}

	@Test
	void serviceVencidosSinBicisEsVacio() {
		when(ordenRepository.ultimoCierrePorBicicleta()).thenReturn(List.of());
		when(bicicletaRepository.findAll()).thenReturn(List.of());

		assertThat(service.serviceVencidos()).isEmpty();
	}

	// ---------------------------------------------------------------- helpers

	private void adminExiste() {
		when(usuarioRepository.findById(ADMIN)).thenReturn(Optional.of(admin));
	}

	private void ordenSeGuarda() {
		when(ordenRepository.save(any(OrdenReparacion.class)))
				.thenAnswer(inv -> Datos.conId(inv.getArgument(0, OrdenReparacion.class), 300L));
	}

	private static AbrirOrdenRequest pedido(Long bicicletaId, Long almacenId) {
		return new AbrirOrdenRequest(bicicletaId, almacenId, TipoOrden.CORRECTIVO, "freno roto");
	}

	private OrdenReparacion orden(long id, Bicicleta bici) {
		return Datos.conId(new OrdenReparacion(bici, TipoOrden.CORRECTIVO, "freno roto", admin), id);
	}

	private Anclaje dock(long id) {
		return Datos.conId(new Anclaje(estacion, (int) id), id);
	}

	private Bicicleta biciEnDock(long id, Anclaje dock) {
		Bicicleta bici = Datos.conId(new Bicicleta("PB-" + id, taller), id);
		bici.anclarEn(dock);
		dock.ocupar();
		return bici;
	}

	private Bicicleta biciEnTaller(long id) {
		Bicicleta bici = Datos.conId(new Bicicleta("PB-" + id, taller), id);
		bici.moverAAlmacen(taller, EstadoBicicleta.EN_REPARACION);
		return bici;
	}

	/** DISPONIBLE, sin dock y sin almacen: como queda una bici con los datos rotos. */
	private static Bicicleta biciSinUbicacion(long id) {
		Bicicleta bici = Datos.conId(new Bicicleta("PB-" + id, null), id);
		ReflectionTestUtils.setField(bici, "estado", EstadoBicicleta.DISPONIBLE);
		return bici;
	}

	private static void assertStatus(ThrowingCallable accion, HttpStatus status, String mensaje) {
		assertThatThrownBy(accion)
				.isInstanceOfSatisfying(ResponseStatusException.class,
						e -> assertThat(e.getStatusCode()).isEqualTo(status))
				.hasMessageContaining(mensaje);
	}
}

package com.mediconecta.modulos.operacion.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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
import com.mediconecta.modulos.estacion.repository.AnclajeRepository;
import com.mediconecta.modulos.estacion.repository.EstacionRepository;
import com.mediconecta.modulos.flota.entity.Bicicleta;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.logistica.service.MovimientoBicisService;
import com.mediconecta.modulos.operacion.dto.OperacionDto.BiciEnAlmacen;
import com.mediconecta.modulos.operacion.dto.OperacionDto.Inconsistencia;
import com.mediconecta.modulos.operacion.dto.OperacionDto.InventarioAlmacen;
import com.mediconecta.modulos.viaje.entity.Viaje;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;
import com.mediconecta.testutil.Datos;

/**
 * Inventario de almacenes y tablero de inconsistencias de OperacionFlotaService, con las dos
 * correcciones que se pueden hacer desde el panel (liberar un dock trabado y mandar una bici
 * perdida al almacen). El umbral de "viaje abierto hace mucho" se configura en 3 horas.
 */
@ExtendWith(MockitoExtension.class)
class InventarioEInconsistenciasTest {

	private static final long ADMIN = 99L;
	private static final long HORAS_VIAJE_ABIERTO = 3;

	@Mock
	private EstacionRepository estacionRepository;
	@Mock
	private AnclajeRepository anclajeRepository;
	@Mock
	private BicicletaRepository bicicletaRepository;
	@Mock
	private AlmacenRepository almacenRepository;
	@Mock
	private ViajeRepository viajeRepository;
	@Mock
	private MovimientoBicisService movimientoBicisService;
	@Mock
	private AuditoriaService auditoriaService;

	private OperacionFlotaService service;

	private Almacen deposito;
	private Estacion plazaItalia;

	@BeforeEach
	void setUp() {
		service = new OperacionFlotaService(estacionRepository, anclajeRepository, bicicletaRepository,
				almacenRepository, viajeRepository, movimientoBicisService, auditoriaService, HORAS_VIAJE_ABIERTO);
		deposito = Datos.conId(new Almacen("Deposito", "Calle 1", 20), 9L);
		plazaItalia = Datos.conId(new Estacion("Plaza Italia", "Av. Santa Fe 1", -34.58, -58.42, 10), 1L);
	}

	// ---------------------------------------------------------------- inventario

	@Test
	void inventarioSinAlmacenesEsVacio() {
		when(bicicletaRepository.findAllConUbicacion()).thenReturn(List.of());
		when(almacenRepository.findAll()).thenReturn(List.of());

		assertThat(service.inventario()).isEmpty();
	}

	@Test
	void inventarioListaLasBicisDeCadaAlmacenOrdenadasPorCodigoYConLosDiasQueLlevan() {
		Almacen vacio = Datos.conId(new Almacen("Deposito Sur", "Calle 2", 5), 10L);
		Instant haceTresDias = Instant.now().minus(Duration.ofDays(3));
		Bicicleta pb200 = biciEnAlmacen(200L, "PB-200", EstadoBicicleta.EN_REPARACION);
		ReflectionTestUtils.setField(pb200, "ubicacionDesde", haceTresDias);
		Bicicleta pb100 = biciEnAlmacen(100L, "PB-100", EstadoBicicleta.DESACTIVADA);
		ReflectionTestUtils.setField(pb100, "ubicacionDesde", null); // bici anterior a que se guardara la fecha
		Bicicleta enLaCalle = biciEnDock(300L, dock(301L));
		when(bicicletaRepository.findAllConUbicacion()).thenReturn(List.of(pb200, enLaCalle, pb100));
		when(almacenRepository.findAll()).thenReturn(List.of(deposito, vacio));

		List<InventarioAlmacen> inventario = service.inventario();

		assertThat(inventario).containsExactly(
				new InventarioAlmacen(9L, "Deposito", 20, 2, List.of(
						new BiciEnAlmacen(100L, "PB-100", EstadoBicicleta.DESACTIVADA, null, null),
						new BiciEnAlmacen(200L, "PB-200", EstadoBicicleta.EN_REPARACION, haceTresDias, 3L))),
				new InventarioAlmacen(10L, "Deposito Sur", 5, 0, List.of()));
	}

	// ---------------------------------------------------------------- inconsistencias

	@Test
	void conLosDatosSanosNoHayInconsistencias() {
		// Sin stubs: los repos mockeados devuelven listas vacias, como una base consistente.
		assertThat(service.inconsistencias()).isEmpty();
	}

	@Test
	void detectaUnaBiciEnViajeSinViajeAbierto() {
		Bicicleta perdida = biciEnDock(11L, dock(101L));
		perdida.retirarDeAnclaje();
		when(bicicletaRepository.enViajeSinViajeAbierto()).thenReturn(List.of(perdida));

		Inconsistencia inconsistencia = unica(service.inconsistencias());

		assertThat(inconsistencia.tipo()).isEqualTo("BICI_EN_VIAJE_SIN_VIAJE");
		assertThat(inconsistencia.severidad()).isEqualTo("ALTA");
		assertThat(inconsistencia.entidad()).isEqualTo("BICICLETA");
		assertThat(inconsistencia.entidadId()).isEqualTo(11L);
		assertThat(inconsistencia.accion()).isEqualTo("BICI_A_ALMACEN");
		assertThat(inconsistencia.descripcion()).contains("PB-11", "EN_VIAJE");
	}

	/** Mas de 24 horas abierto es ALTA; entre el umbral (3 h) y 24 h es MEDIA. */
	@ParameterizedTest(name = "abierto hace {0} min -> {1} h, {2}")
	@CsvSource({
			"180,  3,  MEDIA",
			"1439, 23, MEDIA",
			"1440, 24, ALTA",
			"3000, 50, ALTA" })
	void unViajeAbiertoHaceHorasEsMasGraveDespuesDeUnDia(long minutosAtras, long horas, String severidad) {
		Viaje viaje = Datos.viajeEnCurso(555L, Datos.cliente(10L), minutosAtras);
		when(viajeRepository.abiertosDesde(any())).thenReturn(List.of(viaje));

		Inconsistencia inconsistencia = unica(service.inconsistencias());

		assertThat(inconsistencia.tipo()).isEqualTo("VIAJE_ABIERTO_HACE_HORAS");
		assertThat(inconsistencia.severidad()).isEqualTo(severidad);
		assertThat(inconsistencia.entidad()).isEqualTo("VIAJE");
		assertThat(inconsistencia.entidadId()).isEqualTo(555L);
		assertThat(inconsistencia.accion()).isEqualTo("CERRAR_VIAJE");
		assertThat(inconsistencia.descripcion()).contains("juana10@ejemplo.com", "PB-001",
				"hace " + horas + " h (umbral: 3 h)");
	}

	@Test
	void buscaLosViajesAbiertosAntesDelUmbralConfigurado() {
		Instant antes = Instant.now();
		service.inconsistencias();
		Instant despues = Instant.now();

		ArgumentCaptor<Instant> limite = ArgumentCaptor.forClass(Instant.class);
		verify(viajeRepository).abiertosDesde(limite.capture());
		assertThat(limite.getValue()).isBetween(antes.minus(Duration.ofHours(3)), despues.minus(Duration.ofHours(3)));
	}

	@Test
	void detectaUnDockOcupadoSinBici() {
		Anclaje trabado = dock(104L);
		trabado.ocupar();
		when(anclajeRepository.ocupadosSinBicicleta()).thenReturn(List.of(trabado));

		Inconsistencia inconsistencia = unica(service.inconsistencias());

		assertThat(inconsistencia.tipo()).isEqualTo("DOCK_OCUPADO_SIN_BICI");
		assertThat(inconsistencia.severidad()).isEqualTo("MEDIA");
		assertThat(inconsistencia.entidad()).isEqualTo("ANCLAJE");
		assertThat(inconsistencia.entidadId()).isEqualTo(104L);
		assertThat(inconsistencia.accion()).isEqualTo("LIBERAR_ANCLAJE");
		assertThat(inconsistencia.descripcion()).contains("dock 104 de Plaza Italia");
	}

	@Test
	void detectaUnaBiciAncladaEnUnDockQueFiguraLibre() {
		Anclaje dock = dock(105L);
		Bicicleta bici = biciEnDock(12L, dock);
		dock.liberar(); // la base dice LIBRE, pero la bici sigue apuntando a ese dock
		when(bicicletaRepository.ancladasEnDockNoOcupado()).thenReturn(List.of(bici));

		Inconsistencia inconsistencia = unica(service.inconsistencias());

		assertThat(inconsistencia.tipo()).isEqualTo("BICI_ANCLADA_EN_DOCK_LIBRE");
		assertThat(inconsistencia.severidad()).isEqualTo("MEDIA");
		assertThat(inconsistencia.entidadId()).isEqualTo(12L);
		// No hay correccion automatica: la tiene que revisar alguien.
		assertThat(inconsistencia.accion()).isNull();
		assertThat(inconsistencia.descripcion()).contains("PB-12", "dock 105 de Plaza Italia", "figura LIBRE");
	}

	@Test
	void detectaUnaBiciDisponibleSinAnclaje() {
		Bicicleta suelta = biciSinUbicacion(13L);
		when(bicicletaRepository.disponiblesSinAnclaje()).thenReturn(List.of(suelta));

		Inconsistencia inconsistencia = unica(service.inconsistencias());

		assertThat(inconsistencia.tipo()).isEqualTo("BICI_DISPONIBLE_SIN_ANCLAJE");
		assertThat(inconsistencia.severidad()).isEqualTo("MEDIA");
		assertThat(inconsistencia.entidad()).isEqualTo("BICICLETA");
		assertThat(inconsistencia.entidadId()).isEqualTo(13L);
		assertThat(inconsistencia.accion()).isEqualTo("BICI_A_ALMACEN");
		assertThat(inconsistencia.descripcion()).contains("PB-13", "DISPONIBLE");
	}

	@Test
	void juntaTodasLasInconsistenciasEnUnaSolaLista() {
		Bicicleta enViaje = biciEnDock(11L, dock(101L));
		enViaje.retirarDeAnclaje();
		Anclaje trabado = dock(104L);
		trabado.ocupar();
		when(bicicletaRepository.enViajeSinViajeAbierto()).thenReturn(List.of(enViaje));
		when(viajeRepository.abiertosDesde(any())).thenReturn(List.of(Datos.viajeEnCurso(555L, Datos.cliente(10L), 300)));
		when(anclajeRepository.ocupadosSinBicicleta()).thenReturn(List.of(trabado));
		when(bicicletaRepository.disponiblesSinAnclaje()).thenReturn(List.of(biciSinUbicacion(13L)));

		assertThat(service.inconsistencias()).extracting(Inconsistencia::tipo).containsExactly(
				"BICI_EN_VIAJE_SIN_VIAJE", "VIAJE_ABIERTO_HACE_HORAS", "DOCK_OCUPADO_SIN_BICI",
				"BICI_DISPONIBLE_SIN_ANCLAJE");
	}

	// ---------------------------------------------------------------- liberar anclaje

	@Test
	void liberarUnAnclajeInexistenteDevuelve404() {
		when(anclajeRepository.findParaOcupar(104L)).thenReturn(Optional.empty());

		assertStatus(() -> service.liberarAnclaje(ADMIN, 104L), HttpStatus.NOT_FOUND, "anclaje no encontrado");

		verifyNoInteractions(auditoriaService);
	}

	@Test
	void liberarUnAnclajeQueYaNoEsInconsistenciaDevuelve409() {
		Anclaje conBici = dock(104L);
		conBici.ocupar();
		Anclaje otroTrabado = dock(106L);
		otroTrabado.ocupar();
		when(anclajeRepository.findParaOcupar(104L)).thenReturn(Optional.of(conBici));
		when(anclajeRepository.ocupadosSinBicicleta()).thenReturn(List.of(otroTrabado));

		assertStatus(() -> service.liberarAnclaje(ADMIN, 104L), HttpStatus.CONFLICT, "ya no es una inconsistencia");

		assertThat(conBici.getEstado()).isEqualTo(EstadoDock.OCUPADO);
		verifyNoInteractions(auditoriaService);
	}

	@Test
	void liberarUnAnclajeTrabadoLoDejaLibreYLoAudita() {
		Anclaje trabado = dock(104L);
		trabado.ocupar();
		when(anclajeRepository.findParaOcupar(104L)).thenReturn(Optional.of(trabado));
		when(anclajeRepository.ocupadosSinBicicleta()).thenReturn(List.of(dock(106L), trabado));

		service.liberarAnclaje(ADMIN, 104L);

		assertThat(trabado.getEstado()).isEqualTo(EstadoDock.LIBRE);
		verify(auditoriaService).registrar(ADMIN, "LIBERAR_ANCLAJE", "ANCLAJE", 104L,
				"Dock 104 liberado (figuraba ocupado sin bici)");
	}

	// ---------------------------------------------------------------- bici perdida al almacen

	@Test
	void mandarAlAlmacenUnaBiciInexistenteDevuelve404() {
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.empty());

		assertStatus(() -> service.biciAAlmacen(ADMIN, 11L, 9L), HttpStatus.NOT_FOUND, "bicicleta no encontrada");

		verifyNoInteractions(almacenRepository, auditoriaService);
	}

	@Test
	void mandarAUnAlmacenInexistenteDevuelve404() {
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(biciSinUbicacion(11L)));
		when(almacenRepository.findById(9L)).thenReturn(Optional.empty());

		assertStatus(() -> service.biciAAlmacen(ADMIN, 11L, 9L), HttpStatus.NOT_FOUND, "almacen no encontrado");

		verifyNoInteractions(auditoriaService);
	}

	@Test
	void mandarAlAlmacenUnaBiciQueNoEstaPerdidaDevuelve409YNoLaMueve() {
		Anclaje dock = dock(101L);
		Bicicleta enSuDock = biciEnDock(11L, dock);
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(enSuDock));
		when(almacenRepository.findById(9L)).thenReturn(Optional.of(deposito));
		// Hay otras bicis perdidas, pero no esta.
		when(bicicletaRepository.enViajeSinViajeAbierto()).thenReturn(List.of(biciSinUbicacion(21L)));
		when(bicicletaRepository.disponiblesSinAnclaje()).thenReturn(List.of(biciSinUbicacion(22L)));

		assertStatus(() -> service.biciAAlmacen(ADMIN, 11L, 9L), HttpStatus.CONFLICT, "ya no es una inconsistencia");

		assertThat(enSuDock.getAnclaje()).isSameAs(dock);
		assertThat(enSuDock.getEstado()).isEqualTo(EstadoBicicleta.DISPONIBLE);
		verify(auditoriaService, never()).registrar(anyLong(), anyString(), anyString(), anyLong(), anyString());
	}

	@Test
	void unaBiciEnViajeSinViajeVuelveAlAlmacenDesactivada() {
		Bicicleta perdida = biciEnDock(11L, dock(101L));
		perdida.retirarDeAnclaje();
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(perdida));
		when(almacenRepository.findById(9L)).thenReturn(Optional.of(deposito));
		when(bicicletaRepository.enViajeSinViajeAbierto()).thenReturn(List.of(perdida));

		service.biciAAlmacen(ADMIN, 11L, 9L);

		assertThat(perdida.getAlmacen()).isSameAs(deposito);
		assertThat(perdida.getEstado()).isEqualTo(EstadoBicicleta.DESACTIVADA);
		verify(auditoriaService).registrar(ADMIN, "BICI_A_ALMACEN", "BICICLETA", 11L,
				"PB-11 devuelta al almacén Deposito (estaba perdida)");
	}

	@Test
	void unaBiciDisponibleSinDockVuelveAlAlmacenDesactivada() {
		Bicicleta suelta = biciSinUbicacion(13L);
		when(bicicletaRepository.findById(13L)).thenReturn(Optional.of(suelta));
		when(almacenRepository.findById(9L)).thenReturn(Optional.of(deposito));
		when(bicicletaRepository.enViajeSinViajeAbierto()).thenReturn(List.of());
		when(bicicletaRepository.disponiblesSinAnclaje()).thenReturn(List.of(suelta));

		service.biciAAlmacen(ADMIN, 13L, 9L);

		assertThat(suelta.getAlmacen()).isSameAs(deposito);
		assertThat(suelta.getEstado()).isEqualTo(EstadoBicicleta.DESACTIVADA);
		verify(auditoriaService).registrar(ADMIN, "BICI_A_ALMACEN", "BICICLETA", 13L,
				"PB-13 devuelta al almacén Deposito (estaba perdida)");
	}

	// ---------------------------------------------------------------- helpers

	private Anclaje dock(long id) {
		return Datos.conId(new Anclaje(plazaItalia, (int) id), id);
	}

	private static Bicicleta biciEnDock(long id, Anclaje dock) {
		Bicicleta bici = Datos.conId(new Bicicleta("PB-" + id, null), id);
		bici.anclarEn(dock);
		dock.ocupar();
		return bici;
	}

	private Bicicleta biciEnAlmacen(long id, String codigo, EstadoBicicleta estado) {
		Bicicleta bici = Datos.conId(new Bicicleta(codigo, deposito), id);
		bici.moverAAlmacen(deposito, estado);
		return bici;
	}

	/** DISPONIBLE pero sin dock ni almacen: nadie la puede retirar. */
	private static Bicicleta biciSinUbicacion(long id) {
		Bicicleta bici = Datos.conId(new Bicicleta("PB-" + id, null), id);
		ReflectionTestUtils.setField(bici, "estado", EstadoBicicleta.DISPONIBLE);
		return bici;
	}

	private static Inconsistencia unica(List<Inconsistencia> lista) {
		assertThat(lista).hasSize(1);
		return lista.get(0);
	}

	private static void assertStatus(ThrowingCallable accion, HttpStatus status, String mensaje) {
		assertThatThrownBy(accion)
				.isInstanceOfSatisfying(ResponseStatusException.class,
						e -> assertThat(e.getStatusCode()).isEqualTo(status))
				.hasMessageContaining(mensaje);
	}
}

package com.mediconecta.modulos.operacion.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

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
import com.mediconecta.modulos.estacion.repository.AnclajeRepository;
import com.mediconecta.modulos.estacion.repository.EstacionRepository;
import com.mediconecta.modulos.flota.entity.Bicicleta;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.logistica.dto.MovimientoBicisRequest;
import com.mediconecta.modulos.logistica.dto.MovimientoBicisResponse;
import com.mediconecta.modulos.logistica.service.MovimientoBicisService;
import com.mediconecta.modulos.operacion.dto.OperacionDto.AplicarRebalanceoRequest;
import com.mediconecta.modulos.operacion.dto.OperacionDto.EstadoEstacion;
import com.mediconecta.modulos.operacion.dto.OperacionDto.RebalanceoResponse;
import com.mediconecta.modulos.operacion.dto.OperacionDto.SugerenciaRebalanceo;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;
import com.mediconecta.testutil.Datos;

/**
 * Tablero de rebalanceo: una estacion con 70 % o mas de ocupacion esta LLENA, con 30 % o menos
 * esta VACIA, y se sugiere llevar bicis de las llenas a las vacias hasta dejarlas a la mitad.
 *
 * Cada test arma una "ciudad" chica con estacion(id, nombre, docks, bicis): los primeros
 * `bicis` docks quedan OCUPADOS con una bici DISPONIBLE, el resto LIBRES. Las bicis de la
 * estacion N tienen ids N00, N01, N02...
 */
@ExtendWith(MockitoExtension.class)
class RebalanceoTest {

	private static final long ADMIN = 99L;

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

	private final List<Estacion> estaciones = new ArrayList<>();
	private final List<Anclaje> anclajes = new ArrayList<>();
	private final List<Bicicleta> bicicletas = new ArrayList<>();

	@BeforeEach
	void setUp() {
		service = new OperacionFlotaService(estacionRepository, anclajeRepository, bicicletaRepository,
				almacenRepository, viajeRepository, movimientoBicisService, auditoriaService, 3);
	}

	// ---------------------------------------------------------------- situacion de cada estacion

	/** Limites: 3 de 10 (0.30) todavia es VACIA y 7 de 10 (0.70) ya es LLENA. */
	@ParameterizedTest(name = "{0} bicis en 10 docks -> {2}")
	@CsvSource({
			"0,  0.0, VACIA",
			"3,  0.3, VACIA",
			"4,  0.4, EQUILIBRADA",
			"6,  0.6, EQUILIBRADA",
			"7,  0.7, LLENA",
			"10, 1.0, LLENA" })
	void clasificaLaEstacionSegunSuOcupacion(int bicis, double ocupacion, String situacion) {
		estacion(1, "Plaza Italia", 10, bicis);

		RebalanceoResponse response = rebalancear();

		assertThat(response.estaciones()).containsExactly(
				new EstadoEstacion(1L, "Plaza Italia", 10, 10 - bicis, bicis, ocupacion, situacion));
		assertThat(response.sugerencias()).isEmpty();
	}

	@Test
	void laOcupacionSeRedondeaADosDecimales() {
		estacion(1, "Plaza Italia", 3, 1); // 1/3 = 0.333..., apenas arriba del 30 %

		EstadoEstacion estado = rebalancear().estaciones().get(0);

		assertThat(estado.ocupacion()).isEqualTo(0.33);
		assertThat(estado.situacion()).isEqualTo("EQUILIBRADA");
	}

	@Test
	void losDocksFueraDeServicioNoCuentanYLosOcupadosSinBiciNoSonLibres() {
		Estacion e = estacion(1, "Plaza Italia", 10, 4);
		List<Anclaje> docks = docksDe(e);
		docks.get(4).ocupar(); // trabado sin bici: operativo pero no libre
		docks.get(8).marcarFueraServicio();
		docks.get(9).marcarFueraServicio();

		EstadoEstacion estado = rebalancear().estaciones().get(0);

		assertThat(estado.docksOperativos()).isEqualTo(8);
		assertThat(estado.docksLibres()).isEqualTo(3);
		assertThat(estado.bicisDisponibles()).isEqualTo(4);
		assertThat(estado.ocupacion()).isEqualTo(0.5);
		assertThat(estado.situacion()).isEqualTo("EQUILIBRADA");
	}

	@Test
	void soloCuentanLasBicisDisponiblesAncladas() {
		estacion(1, "Plaza Italia", 10, 7); // 7/10 seria LLENA...
		Bicicleta rota = bicicletas.get(0);
		// ...pero una de esas bicis figura EN_REPARACION (dato inconsistente) y no se puede retirar.
		ReflectionTestUtils.setField(rota, "estado", EstadoBicicleta.EN_REPARACION);
		Almacen deposito = Datos.almacen(9L);
		bicicletas.add(Datos.conId(new Bicicleta("ALM-1", deposito), 900L)); // en un almacen: no es de ninguna estacion

		EstadoEstacion estado = rebalancear().estaciones().get(0);

		assertThat(estado.bicisDisponibles()).isEqualTo(6);
		assertThat(estado.situacion()).isEqualTo("EQUILIBRADA");
	}

	@Test
	void unaEstacionSinDocksOperativosQuedaEquilibradaYNoParticipa() {
		estacion(1, "Sin docks", 0, 0);
		Estacion rota = estacion(2, "Toda rota", 2, 0);
		docksDe(rota).forEach(Anclaje::marcarFueraServicio);
		estacion(3, "Llena", 10, 10);

		RebalanceoResponse response = rebalancear();

		assertThat(response.estaciones()).extracting(EstadoEstacion::situacion)
				.containsExactly("EQUILIBRADA", "EQUILIBRADA", "LLENA");
		assertThat(response.estaciones().get(0).ocupacion()).isZero();
		assertThat(response.estaciones().get(1).ocupacion()).isZero();
		assertThat(response.sugerencias()).isEmpty();
	}

	@Test
	void lasEstacionesInactivasNoAparecen() {
		estacion(1, "Activa", 10, 5);
		estacion(2, "Cerrada", 10, 10).desactivar();

		assertThat(rebalancear().estaciones()).extracting(EstadoEstacion::estacionId).containsExactly(1L);
	}

	// ---------------------------------------------------------------- sugerencias

	@Test
	void sugiereLlevarDeLaLlenaALaVaciaHastaDejarlasALaMitad() {
		estacion(1, "Constitucion", 10, 9); // sobran 9 - 5 = 4
		estacion(2, "Retiro", 10, 1); // faltan 5 - 1 = 4

		List<SugerenciaRebalanceo> sugerencias = rebalancear().sugerencias();

		assertThat(sugerencias).containsExactly(new SugerenciaRebalanceo(1L, "Constitucion", 2L, "Retiro", 4,
				List.of(100L, 101L, 102L, 103L), List.of("B100", "B101", "B102", "B103"),
				"Constitucion tiene de sobra y Retiro se está quedando sin bicis"));
	}

	@Test
	void loQueFaltaSeLimitaALosDocksLibresDelDestino() {
		estacion(1, "Constitucion", 10, 9); // sobran 4
		Estacion retiro = estacion(2, "Retiro", 10, 1); // faltarian 4...
		List<Anclaje> docks = docksDe(retiro);
		for (int i = 1; i <= 7; i++) {
			docks.get(i).ocupar(); // ...pero 7 docks estan trabados: solo quedan 2 libres
		}

		List<SugerenciaRebalanceo> sugerencias = rebalancear().sugerencias();

		assertThat(sugerencias).singleElement().satisfies(s -> {
			assertThat(s.cantidad()).isEqualTo(2);
			assertThat(s.bicicletaIds()).containsExactly(100L, 101L);
		});
	}

	@Test
	void primeroSeUsaLaEstacionQueTieneMasDeSobra() {
		estacion(1, "Sobran tres", 10, 8);
		estacion(2, "Sobran cinco", 10, 10);
		estacion(3, "Vacia", 10, 0); // faltan 5

		List<SugerenciaRebalanceo> sugerencias = rebalancear().sugerencias();

		// Con la de 5 alcanza: no hace falta un segundo viaje del camion.
		assertThat(sugerencias).singleElement().satisfies(s -> {
			assertThat(s.origenEstacionId()).isEqualTo(2L);
			assertThat(s.destinoEstacionId()).isEqualTo(3L);
			assertThat(s.cantidad()).isEqualTo(5);
		});
	}

	@Test
	void primeroSeAtiendeLaEstacionQueMasNecesita() {
		estacion(1, "Sobran cinco", 10, 10);
		estacion(2, "Faltan dos", 10, 3);
		estacion(3, "Faltan cinco", 10, 0);

		List<SugerenciaRebalanceo> sugerencias = rebalancear().sugerencias();

		// Las 5 que sobran van todas a la que mas necesita; a la otra ya no le queda nada para darle.
		assertThat(sugerencias).singleElement().satisfies(s -> {
			assertThat(s.destinoEstacionId()).isEqualTo(3L);
			assertThat(s.cantidad()).isEqualTo(5);
		});
	}

	@Test
	void unDestinoSePuedeCompletarConVariasEstacionesDeOrigen() {
		estacion(1, "Sobran tres", 10, 8);
		estacion(2, "Sobran dos", 10, 7);
		estacion(3, "Vacia", 10, 0); // faltan 5

		List<SugerenciaRebalanceo> sugerencias = rebalancear().sugerencias();

		assertThat(sugerencias).extracting(SugerenciaRebalanceo::origenEstacionId, SugerenciaRebalanceo::cantidad)
				.containsExactly(tuple(1L, 3), tuple(2L, 2));
		assertThat(sugerencias).extracting(SugerenciaRebalanceo::destinoEstacionId).containsOnly(3L);
	}

	@Test
	void unaMismaBiciNoSeSugiereParaDosDestinos() {
		estacion(1, "Sobran cinco", 10, 10);
		estacion(2, "Faltan tres", 10, 2);
		estacion(3, "Faltan dos", 10, 3);

		List<SugerenciaRebalanceo> sugerencias = rebalancear().sugerencias();

		assertThat(sugerencias).hasSize(2);
		assertThat(sugerencias.get(0).bicicletaIds()).containsExactly(100L, 101L, 102L);
		assertThat(sugerencias.get(1).bicicletaIds()).containsExactly(103L, 104L);
	}

	/** Limites del "al menos una": 3 docks llenos ceden 1 (ideal 2) y 2 docks vacios piden 1 (ideal 1). */
	@Test
	void estacionesChicasCedenYPidenDeAUnaBici() {
		estacion(1, "Tres docks llenos", 3, 3);
		estacion(2, "Dos docks vacios", 2, 0);

		List<SugerenciaRebalanceo> sugerencias = rebalancear().sugerencias();

		assertThat(sugerencias).singleElement().satisfies(s -> {
			assertThat(s.origenEstacionId()).isEqualTo(1L);
			assertThat(s.destinoEstacionId()).isEqualTo(2L);
			assertThat(s.cantidad()).isEqualTo(1);
		});
	}

	@Test
	void unaEstacionLlenaQueYaEstaEnSuIdealNoCedeBicis() {
		estacion(1, "Un dock lleno", 1, 1); // LLENA, pero el ideal de 1 dock es 1 bici
		estacion(2, "Vacia", 10, 0);

		RebalanceoResponse response = rebalancear();

		assertThat(response.estaciones().get(0).situacion()).isEqualTo("LLENA");
		assertThat(response.sugerencias()).isEmpty();
	}

	@Test
	void sinEstacionesNoHayNadaQueSugerir() {
		RebalanceoResponse response = rebalancear();

		assertThat(response.estaciones()).isEmpty();
		assertThat(response.sugerencias()).isEmpty();
	}

	// ---------------------------------------------------------------- aplicar

	@Test
	void aplicarConOrigenIgualAlDestinoDevuelve400() {
		assertThatThrownBy(() -> service.aplicarRebalanceo(ADMIN, new AplicarRebalanceoRequest(1L, 1L, List.of(100L))))
				.isInstanceOfSatisfying(ResponseStatusException.class,
						e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST))
				.hasMessageContaining("misma estación");

		verifyNoInteractions(movimientoBicisService, auditoriaService);
	}

	@Test
	void aplicarReusaElTrasladoEnLoteYLoAudita() {
		when(movimientoBicisService.registrar(eq(ADMIN), any(MovimientoBicisRequest.class)))
				.thenReturn(new MovimientoBicisResponse(77L, ADMIN, Instant.now(), 1L, null, 2L, null, List.of(100L, 101L)));

		Long movimientoId = service.aplicarRebalanceo(ADMIN, new AplicarRebalanceoRequest(1L, 2L, List.of(100L, 101L)));

		assertThat(movimientoId).isEqualTo(77L);
		ArgumentCaptor<MovimientoBicisRequest> pedido = ArgumentCaptor.forClass(MovimientoBicisRequest.class);
		verify(movimientoBicisService).registrar(eq(ADMIN), pedido.capture());
		// De estacion a estacion: los ids de almacen van en null.
		assertThat(pedido.getValue()).isEqualTo(new MovimientoBicisRequest(1L, null, 2L, null, List.of(100L, 101L)));
		verify(auditoriaService).registrar(ADMIN, "REBALANCEAR", "ESTACION", 1L,
				"2 bici(s) de la estación 1 a la 2 (movimiento #77)");
	}

	// ---------------------------------------------------------------- helpers

	private RebalanceoResponse rebalancear() {
		when(estacionRepository.findAll()).thenReturn(estaciones);
		when(anclajeRepository.findAllConEstacion()).thenReturn(anclajes);
		when(bicicletaRepository.findAllConUbicacion()).thenReturn(bicicletas);
		return service.rebalanceo();
	}

	private Estacion estacion(long id, String nombre, int docks, int bicis) {
		Estacion estacion = Datos.conId(new Estacion(nombre, "Calle " + id, -34.6, -58.4, docks), id);
		estaciones.add(estacion);
		for (int i = 0; i < docks; i++) {
			long dockId = id * 100 + i;
			Anclaje dock = Datos.conId(new Anclaje(estacion, i + 1), dockId);
			anclajes.add(dock);
			if (i < bicis) {
				Bicicleta bici = Datos.conId(new Bicicleta("B" + dockId, null), dockId);
				bici.anclarEn(dock);
				dock.ocupar();
				bicicletas.add(bici);
			}
		}
		return estacion;
	}

	private List<Anclaje> docksDe(Estacion estacion) {
		return anclajes.stream().filter(a -> a.getEstacion() == estacion).toList();
	}
}

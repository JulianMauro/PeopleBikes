package com.mediconecta.modulos.logistica.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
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

import com.mediconecta.modulos.almacen.entity.Almacen;
import com.mediconecta.modulos.almacen.repository.AlmacenRepository;
import com.mediconecta.modulos.estacion.entity.Anclaje;
import com.mediconecta.modulos.estacion.entity.Estacion;
import com.mediconecta.modulos.estacion.entity.EstadoDock;
import com.mediconecta.modulos.estacion.repository.AnclajeRepository;
import com.mediconecta.modulos.estacion.repository.EstacionRepository;
import com.mediconecta.modulos.flota.entity.Bicicleta;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.logistica.dto.MovimientoBicisRequest;
import com.mediconecta.modulos.logistica.dto.MovimientoBicisResponse;
import com.mediconecta.modulos.logistica.entity.MovimientoBiciItem;
import com.mediconecta.modulos.logistica.entity.MovimientoBicis;
import com.mediconecta.modulos.logistica.repository.MovimientoBiciItemRepository;
import com.mediconecta.modulos.logistica.repository.MovimientoBicisRepository;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.testutil.Datos;

/**
 * Unit test del traslado en lote (el "camion"): valida origen/destino polimorficos, que cada
 * bici este realmente en el origen, y que al moverla se liberen y ocupen los docks correctos.
 */
@ExtendWith(MockitoExtension.class)
class MovimientoBicisServiceTest {

	private static final long ADMIN = 99L;

	@Mock
	private MovimientoBicisRepository movimientoBicisRepository;
	@Mock
	private MovimientoBiciItemRepository movimientoBiciItemRepository;
	@Mock
	private BicicletaRepository bicicletaRepository;
	@Mock
	private EstacionRepository estacionRepository;
	@Mock
	private AlmacenRepository almacenRepository;
	@Mock
	private AnclajeRepository anclajeRepository;
	@Mock
	private UsuarioRepository usuarioRepository;

	private MovimientoBicisService service;

	private Usuario admin;
	private Estacion constitucion;
	private Estacion retiro;
	private Almacen deposito;
	private Almacen taller;

	@BeforeEach
	void setUp() {
		service = new MovimientoBicisService(movimientoBicisRepository, movimientoBiciItemRepository,
				bicicletaRepository, estacionRepository, almacenRepository, anclajeRepository, usuarioRepository);
		admin = Datos.admin(ADMIN);
		constitucion = estacion(1L, "Constitucion");
		retiro = estacion(2L, "Retiro");
		deposito = Datos.conId(new Almacen("Deposito", "Calle 1", 50), 9L);
		taller = Datos.conId(new Almacen("Taller", "Calle 2", 50), 10L);
	}

	// ---------------------------------------------------------------- validaciones del pedido

	@Test
	void sinElAdminEnLaBaseFallaYNoRegistraNada() {
		when(usuarioRepository.findById(ADMIN)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.registrar(ADMIN, new MovimientoBicisRequest(1L, null, null, 9L, List.of(11L))))
				.isInstanceOf(IllegalStateException.class);

		verifyNoInteractions(movimientoBicisRepository);
	}

	/** Origen: exactamente uno entre estacion y almacen. Vacio en el CSV = null. */
	@ParameterizedTest
	@CsvSource({ ",", "1,9" })
	void unOrigenConAmbosONingunoDevuelve400(Long origenEstacionId, Long origenAlmacenId) {
		adminExiste();

		assertStatus(() -> service.registrar(ADMIN,
				new MovimientoBicisRequest(origenEstacionId, origenAlmacenId, null, 10L, List.of(11L))),
				HttpStatus.BAD_REQUEST, "el origen debe ser exactamente una estacion o un almacen");

		verifyNoInteractions(estacionRepository, almacenRepository, movimientoBicisRepository, bicicletaRepository);
	}

	@ParameterizedTest
	@CsvSource({ ",", "2,10" })
	void unDestinoConAmbosONingunoDevuelve400(Long destinoEstacionId, Long destinoAlmacenId) {
		adminExiste();

		assertStatus(() -> service.registrar(ADMIN,
				new MovimientoBicisRequest(1L, null, destinoEstacionId, destinoAlmacenId, List.of(11L))),
				HttpStatus.BAD_REQUEST, "el destino debe ser exactamente una estacion o un almacen");

		verifyNoInteractions(movimientoBicisRepository, bicicletaRepository);
	}

	@Test
	void unaEstacionDeOrigenInexistenteDevuelve404() {
		adminExiste();
		when(estacionRepository.findById(1L)).thenReturn(Optional.empty());

		assertStatus(() -> service.registrar(ADMIN, new MovimientoBicisRequest(1L, null, null, 9L, List.of(11L))),
				HttpStatus.NOT_FOUND, "estacion no encontrada");

		verifyNoInteractions(movimientoBicisRepository);
	}

	@Test
	void unAlmacenDeDestinoInexistenteDevuelve404() {
		adminExiste();
		when(estacionRepository.findById(1L)).thenReturn(Optional.of(constitucion));
		when(almacenRepository.findById(9L)).thenReturn(Optional.empty());

		assertStatus(() -> service.registrar(ADMIN, new MovimientoBicisRequest(1L, null, null, 9L, List.of(11L))),
				HttpStatus.NOT_FOUND, "almacen no encontrado");

		verifyNoInteractions(movimientoBicisRepository);
	}

	@Test
	void unaBiciInexistenteDevuelve404ConSuId() {
		adminExiste();
		movimientoSeGuarda();
		when(almacenRepository.findById(9L)).thenReturn(Optional.of(deposito));
		when(estacionRepository.findById(2L)).thenReturn(Optional.of(retiro));
		when(bicicletaRepository.findById(77L)).thenReturn(Optional.empty());

		assertStatus(() -> service.registrar(ADMIN, new MovimientoBicisRequest(null, 9L, 2L, null, List.of(77L))),
				HttpStatus.NOT_FOUND, "bicicleta 77 no encontrada");

		verify(movimientoBiciItemRepository, never()).save(any());
	}

	// ---------------------------------------------------------------- estacion -> almacen

	@Test
	void deEstacionAAlmacenLiberaLosDocksYDejaLasBicisDesactivadas() {
		adminExiste();
		movimientoSeGuarda();
		Anclaje dock1 = dock(101L, constitucion);
		Anclaje dock2 = dock(102L, constitucion);
		Bicicleta b11 = biciEnDock(11L, dock1);
		Bicicleta b12 = biciEnDock(12L, dock2);
		when(estacionRepository.findById(1L)).thenReturn(Optional.of(constitucion));
		when(almacenRepository.findById(9L)).thenReturn(Optional.of(deposito));
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(b11));
		when(bicicletaRepository.findById(12L)).thenReturn(Optional.of(b12));

		MovimientoBicisResponse response = service.registrar(ADMIN,
				new MovimientoBicisRequest(1L, null, null, 9L, List.of(11L, 12L)));

		assertThat(dock1.getEstado()).isEqualTo(EstadoDock.LIBRE);
		assertThat(dock2.getEstado()).isEqualTo(EstadoDock.LIBRE);
		for (Bicicleta b : List.of(b11, b12)) {
			assertThat(b.getAnclaje()).isNull();
			assertThat(b.getAlmacen()).isSameAs(deposito);
			assertThat(b.getEstado()).isEqualTo(EstadoBicicleta.DESACTIVADA);
		}
		assertThat(response).isEqualTo(new MovimientoBicisResponse(500L, ADMIN, response.fecha(), 1L, null, null, 9L,
				List.of(11L, 12L)));
		assertThat(response.fecha()).isNotNull();

		// Una linea de detalle por bici, colgada del movimiento guardado.
		ArgumentCaptor<MovimientoBiciItem> items = ArgumentCaptor.forClass(MovimientoBiciItem.class);
		verify(movimientoBiciItemRepository, times(2)).save(items.capture());
		assertThat(items.getAllValues()).extracting(MovimientoBiciItem::getBicicleta).containsExactly(b11, b12);
		assertThat(items.getAllValues()).extracting(i -> i.getMovimiento().getId()).containsOnly(500L);
	}

	@Test
	void elMovimientoGuardaQuienLoHizoYDeDondeADonde() {
		adminExiste();
		movimientoSeGuarda();
		Bicicleta b11 = biciEnDock(11L, dock(101L, constitucion));
		when(estacionRepository.findById(1L)).thenReturn(Optional.of(constitucion));
		when(almacenRepository.findById(9L)).thenReturn(Optional.of(deposito));
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(b11));

		service.registrar(ADMIN, new MovimientoBicisRequest(1L, null, null, 9L, List.of(11L)));

		ArgumentCaptor<MovimientoBicis> movimiento = ArgumentCaptor.forClass(MovimientoBicis.class);
		verify(movimientoBicisRepository).save(movimiento.capture());
		assertThat(movimiento.getValue().getAdmin()).isSameAs(admin);
		assertThat(movimiento.getValue().getOrigenEstacion()).isSameAs(constitucion);
		assertThat(movimiento.getValue().getOrigenAlmacen()).isNull();
		assertThat(movimiento.getValue().getDestinoEstacion()).isNull();
		assertThat(movimiento.getValue().getDestinoAlmacen()).isSameAs(deposito);
	}

	@Test
	void unaBiciQueEstaEnOtraEstacionDevuelve409YNoSeTocaSuDock() {
		adminExiste();
		movimientoSeGuarda();
		Anclaje dockDeRetiro = dock(201L, retiro);
		Bicicleta b11 = biciEnDock(11L, dockDeRetiro);
		when(estacionRepository.findById(1L)).thenReturn(Optional.of(constitucion));
		when(almacenRepository.findById(9L)).thenReturn(Optional.of(deposito));
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(b11));

		assertStatus(() -> service.registrar(ADMIN, new MovimientoBicisRequest(1L, null, null, 9L, List.of(11L))),
				HttpStatus.CONFLICT, "la bicicleta PB-11 no esta en la estacion de origen indicada");

		assertThat(b11.getAnclaje()).isSameAs(dockDeRetiro);
		assertThat(dockDeRetiro.getEstado()).isEqualTo(EstadoDock.OCUPADO);
		verify(movimientoBiciItemRepository, never()).save(any());
	}

	@Test
	void unaBiciQueEstaEnUnAlmacenNoPuedeSalirDeUnaEstacion() {
		adminExiste();
		movimientoSeGuarda();
		Bicicleta b11 = biciEnAlmacen(11L, deposito);
		when(estacionRepository.findById(1L)).thenReturn(Optional.of(constitucion));
		when(almacenRepository.findById(10L)).thenReturn(Optional.of(taller));
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(b11));

		assertStatus(() -> service.registrar(ADMIN, new MovimientoBicisRequest(1L, null, null, 10L, List.of(11L))),
				HttpStatus.CONFLICT, "no esta en la estacion de origen");

		assertThat(b11.getAlmacen()).isSameAs(deposito);
	}

	// ---------------------------------------------------------------- almacen -> estacion

	@Test
	void deAlmacenAEstacionAnclaCadaBiciEnUnDockLibreDistinto() {
		adminExiste();
		movimientoSeGuarda();
		Anclaje ocupado = dock(201L, retiro);
		ocupado.ocupar();
		Anclaje libre1 = dock(202L, retiro);
		Anclaje libre2 = dock(203L, retiro);
		docksDeLaEstacion(retiro, List.of(ocupado, libre1, libre2));
		Bicicleta b11 = biciEnAlmacen(11L, deposito);
		Bicicleta b12 = biciEnAlmacen(12L, deposito);
		when(almacenRepository.findById(9L)).thenReturn(Optional.of(deposito));
		when(estacionRepository.findById(2L)).thenReturn(Optional.of(retiro));
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(b11));
		when(bicicletaRepository.findById(12L)).thenReturn(Optional.of(b12));

		MovimientoBicisResponse response = service.registrar(ADMIN,
				new MovimientoBicisRequest(null, 9L, 2L, null, List.of(11L, 12L)));

		assertThat(b11.getAnclaje()).isSameAs(libre1);
		assertThat(b12.getAnclaje()).isSameAs(libre2);
		assertThat(List.of(libre1, libre2)).extracting(Anclaje::getEstado).containsOnly(EstadoDock.OCUPADO);
		assertThat(List.of(b11, b12)).allSatisfy(b -> {
			assertThat(b.getEstado()).isEqualTo(EstadoBicicleta.DISPONIBLE);
			assertThat(b.getAlmacen()).isNull();
		});
		assertThat(response.origenAlmacenId()).isEqualTo(9L);
		assertThat(response.origenEstacionId()).isNull();
		assertThat(response.destinoEstacionId()).isEqualTo(2L);
		assertThat(response.destinoAlmacenId()).isNull();
		assertThat(response.bicicletaIds()).containsExactly(11L, 12L);
	}

	@Test
	void unaEstacionDestinoSinDocksLibresDevuelve409() {
		adminExiste();
		movimientoSeGuarda();
		Anclaje ocupado = dock(201L, retiro);
		ocupado.ocupar();
		docksDeLaEstacion(retiro, List.of(ocupado));
		Bicicleta b11 = biciEnAlmacen(11L, deposito);
		when(almacenRepository.findById(9L)).thenReturn(Optional.of(deposito));
		when(estacionRepository.findById(2L)).thenReturn(Optional.of(retiro));
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(b11));

		assertStatus(() -> service.registrar(ADMIN, new MovimientoBicisRequest(null, 9L, 2L, null, List.of(11L))),
				HttpStatus.CONFLICT, "no hay anclajes libres en la estacion destino Retiro");

		verify(movimientoBiciItemRepository, never()).save(any());
	}

	/** Limite de capacidad: con un solo dock libre, la segunda bici del lote ya no entra. */
	@Test
	void unLoteMasGrandeQueLosDocksLibresFallaEnLaBiciQueNoEntra() {
		adminExiste();
		movimientoSeGuarda();
		Anclaje libre = dock(202L, retiro);
		docksDeLaEstacion(retiro, List.of(libre));
		Bicicleta b11 = biciEnAlmacen(11L, deposito);
		Bicicleta b12 = biciEnAlmacen(12L, deposito);
		when(almacenRepository.findById(9L)).thenReturn(Optional.of(deposito));
		when(estacionRepository.findById(2L)).thenReturn(Optional.of(retiro));
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(b11));
		when(bicicletaRepository.findById(12L)).thenReturn(Optional.of(b12));

		assertStatus(() -> service.registrar(ADMIN, new MovimientoBicisRequest(null, 9L, 2L, null, List.of(11L, 12L))),
				HttpStatus.CONFLICT, "no hay anclajes libres");

		verify(movimientoBiciItemRepository, times(1)).save(any());
	}

	@Test
	void unaBiciQueEstaEnOtroAlmacenDevuelve409() {
		adminExiste();
		movimientoSeGuarda();
		Bicicleta b11 = biciEnAlmacen(11L, taller);
		when(almacenRepository.findById(9L)).thenReturn(Optional.of(deposito));
		when(estacionRepository.findById(2L)).thenReturn(Optional.of(retiro));
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(b11));

		assertStatus(() -> service.registrar(ADMIN, new MovimientoBicisRequest(null, 9L, 2L, null, List.of(11L))),
				HttpStatus.CONFLICT, "la bicicleta PB-11 no esta en el almacen de origen indicado");

		assertThat(b11.getAlmacen()).isSameAs(taller);
		verifyNoInteractions(anclajeRepository);
	}

	@Test
	void unaBiciAncladaNoPuedeSalirDeUnAlmacen() {
		adminExiste();
		movimientoSeGuarda();
		Anclaje dock = dock(101L, constitucion);
		Bicicleta b11 = biciEnDock(11L, dock);
		when(almacenRepository.findById(9L)).thenReturn(Optional.of(deposito));
		when(estacionRepository.findById(2L)).thenReturn(Optional.of(retiro));
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(b11));

		assertStatus(() -> service.registrar(ADMIN, new MovimientoBicisRequest(null, 9L, 2L, null, List.of(11L))),
				HttpStatus.CONFLICT, "no esta en el almacen de origen");

		assertThat(b11.getAnclaje()).isSameAs(dock);
		assertThat(dock.getEstado()).isEqualTo(EstadoDock.OCUPADO);
	}

	// ---------------------------------------------------------------- estacion -> estacion y almacen -> almacen

	@Test
	void deEstacionAEstacionLiberaElDockDeOrigenYOcupaUnoDelDestino() {
		adminExiste();
		movimientoSeGuarda();
		Anclaje origen = dock(101L, constitucion);
		Anclaje destino = dock(202L, retiro);
		docksDeLaEstacion(retiro, List.of(destino));
		Bicicleta b11 = biciEnDock(11L, origen);
		when(estacionRepository.findById(1L)).thenReturn(Optional.of(constitucion));
		when(estacionRepository.findById(2L)).thenReturn(Optional.of(retiro));
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(b11));

		service.registrar(ADMIN, new MovimientoBicisRequest(1L, null, 2L, null, List.of(11L)));

		assertThat(origen.getEstado()).isEqualTo(EstadoDock.LIBRE);
		assertThat(destino.getEstado()).isEqualTo(EstadoDock.OCUPADO);
		assertThat(b11.getAnclaje()).isSameAs(destino);
		assertThat(b11.getEstado()).isEqualTo(EstadoBicicleta.DISPONIBLE);
	}

	@Test
	void todaBiciQueEntraAUnAlmacenQuedaDesactivadaAunqueVengaDeOtroAlmacen() {
		adminExiste();
		movimientoSeGuarda();
		Bicicleta b11 = biciEnAlmacen(11L, deposito);
		when(almacenRepository.findById(9L)).thenReturn(Optional.of(deposito));
		when(almacenRepository.findById(10L)).thenReturn(Optional.of(taller));
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(b11));

		MovimientoBicisResponse response = service.registrar(ADMIN,
				new MovimientoBicisRequest(null, 9L, null, 10L, List.of(11L)));

		assertThat(b11.getAlmacen()).isSameAs(taller);
		assertThat(b11.getEstado()).isEqualTo(EstadoBicicleta.DESACTIVADA);
		assertThat(response.origenAlmacenId()).isEqualTo(9L);
		assertThat(response.destinoAlmacenId()).isEqualTo(10L);
		verifyNoInteractions(anclajeRepository, estacionRepository);
	}

	// ---------------------------------------------------------------- bicis en reparacion y capacidad del almacen

	@ParameterizedTest(name = "una bici EN_REPARACION no sale del almacen hacia {0}")
	@CsvSource({ "estacion", "almacen" })
	void unaBiciEnReparacionNoSeMueveHastaCerrarLaOrden(String destino) {
		// Defecto D-22: salia DISPONIBLE (o DESACTIVADA) con la orden de mantenimiento abierta.
		adminExiste();
		movimientoSeGuarda();
		Bicicleta b11 = biciEnAlmacen(11L, deposito);
		b11.moverAAlmacen(deposito, EstadoBicicleta.EN_REPARACION);
		when(almacenRepository.findById(9L)).thenReturn(Optional.of(deposito));
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(b11));
		MovimientoBicisRequest pedido;
		if (destino.equals("estacion")) {
			when(estacionRepository.findById(2L)).thenReturn(Optional.of(retiro));
			pedido = new MovimientoBicisRequest(null, 9L, 2L, null, List.of(11L));
		} else {
			when(almacenRepository.findById(10L)).thenReturn(Optional.of(taller));
			pedido = new MovimientoBicisRequest(null, 9L, null, 10L, List.of(11L));
		}

		assertStatus(() -> service.registrar(ADMIN, pedido), HttpStatus.CONFLICT,
				"la bicicleta PB-11 esta en reparacion: cerra su orden de mantenimiento");

		assertThat(b11.getAlmacen()).isSameAs(deposito);
		assertThat(b11.getEstado()).isEqualTo(EstadoBicicleta.EN_REPARACION);
		verifyNoInteractions(anclajeRepository, movimientoBiciItemRepository);
	}

	@Test
	void unLoteQueNoEntraEnElAlmacenDestinoNoMueveNinguna() {
		// Defecto D-24: el almacen recibia bicis por encima de su capacidad.
		adminExiste();
		Almacen chico = Datos.conId(new Almacen("Chico", "Calle 3", 3), 12L);
		when(estacionRepository.findById(1L)).thenReturn(Optional.of(constitucion));
		when(almacenRepository.findById(12L)).thenReturn(Optional.of(chico));
		when(bicicletaRepository.countByAlmacenId(12L)).thenReturn(2L);

		assertStatus(() -> service.registrar(ADMIN, new MovimientoBicisRequest(1L, null, null, 12L, List.of(11L, 12L))),
				HttpStatus.CONFLICT, "el almacen Chico tiene lugar para 1 bicis y el traslado lleva 2");

		verifyNoInteractions(movimientoBicisRepository);
		verify(bicicletaRepository, never()).findById(any());
	}

	@Test
	void unLoteQueLlenaJustoElAlmacenEntra() {
		adminExiste();
		movimientoSeGuarda();
		Almacen chico = Datos.conId(new Almacen("Chico", "Calle 3", 3), 12L);
		Anclaje dock = dock(101L, constitucion);
		Bicicleta b11 = biciEnDock(11L, dock);
		when(estacionRepository.findById(1L)).thenReturn(Optional.of(constitucion));
		when(almacenRepository.findById(12L)).thenReturn(Optional.of(chico));
		when(bicicletaRepository.countByAlmacenId(12L)).thenReturn(2L);
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(b11));

		service.registrar(ADMIN, new MovimientoBicisRequest(1L, null, null, 12L, List.of(11L)));

		assertThat(b11.getAlmacen()).isSameAs(chico);
	}

	@Test
	void unIdRepetidoEnElLoteOcupaUnSoloLugar() {
		adminExiste();
		Almacen chico = Datos.conId(new Almacen("Chico", "Calle 3", 3), 12L);
		when(estacionRepository.findById(1L)).thenReturn(Optional.of(constitucion));
		when(almacenRepository.findById(12L)).thenReturn(Optional.of(chico));
		when(bicicletaRepository.countByAlmacenId(12L)).thenReturn(3L);

		assertStatus(() -> service.registrar(ADMIN, new MovimientoBicisRequest(1L, null, null, 12L, List.of(11L, 11L))),
				HttpStatus.CONFLICT, "tiene lugar para 0 bicis y el traslado lleva 1");
	}

	@Test
	void dentroDelMismoAlmacenNoSeCuentaLugar() {
		adminExiste();
		movimientoSeGuarda();
		Bicicleta b11 = biciEnAlmacen(11L, deposito);
		when(almacenRepository.findById(9L)).thenReturn(Optional.of(deposito));
		when(bicicletaRepository.findById(11L)).thenReturn(Optional.of(b11));

		service.registrar(ADMIN, new MovimientoBicisRequest(null, 9L, null, 9L, List.of(11L)));

		assertThat(b11.getAlmacen()).isSameAs(deposito);
		verify(bicicletaRepository, never()).countByAlmacenId(any());
	}

	// ---------------------------------------------------------------- helpers

	private void adminExiste() {
		when(usuarioRepository.findById(ADMIN)).thenReturn(Optional.of(admin));
	}

	private void movimientoSeGuarda() {
		when(movimientoBicisRepository.save(any(MovimientoBicis.class)))
				.thenAnswer(inv -> Datos.conId(inv.getArgument(0, MovimientoBicis.class), 500L));
	}

	/** El repo devuelve los docks LIBRE de la estacion en el momento de la consulta, como la base. */
	private void docksDeLaEstacion(Estacion estacion, List<Anclaje> docks) {
		List<Anclaje> todos = new ArrayList<>(docks);
		when(anclajeRepository.findByEstacionIdAndEstado(estacion.getId(), EstadoDock.LIBRE))
				.thenAnswer(inv -> todos.stream().filter(d -> d.getEstado() == EstadoDock.LIBRE).toList());
	}

	private static Estacion estacion(long id, String nombre) {
		return Datos.conId(new Estacion(nombre, "Av. Siempre Viva " + id, -34.6, -58.4, 10), id);
	}

	private static Anclaje dock(long id, Estacion estacion) {
		return Datos.conId(new Anclaje(estacion, (int) id), id);
	}

	private Bicicleta biciEnDock(long id, Anclaje dock) {
		Bicicleta bici = Datos.conId(new Bicicleta("PB-" + id, deposito), id);
		bici.anclarEn(dock);
		dock.ocupar();
		return bici;
	}

	private static Bicicleta biciEnAlmacen(long id, Almacen almacen) {
		return Datos.conId(new Bicicleta("PB-" + id, almacen), id);
	}

	private static void assertStatus(ThrowingCallable accion, HttpStatus status, String mensaje) {
		assertThatThrownBy(accion)
				.isInstanceOfSatisfying(ResponseStatusException.class,
						e -> assertThat(e.getStatusCode()).isEqualTo(status))
				.hasMessageContaining(mensaje);
	}
}

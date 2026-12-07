package com.mediconecta.modulos.flota;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.mediconecta.modulos.almacen.entity.Almacen;
import com.mediconecta.modulos.almacen.repository.AlmacenRepository;
import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.estacion.entity.Anclaje;
import com.mediconecta.modulos.flota.controller.BicicletaController;
import com.mediconecta.modulos.flota.entity.Bicicleta;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.flota.service.BicicletaService;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;
import com.mediconecta.testutil.Datos;
import com.mediconecta.modulos.mantenimiento.repository.OrdenReparacionRepository;
import com.mediconecta.web.GlobalExceptionHandler;

/**
 * Maquina de estados de la bicicleta (punto 23): toda transicion invalida da 409 y no cambia nada.
 *
 * El admin cambia el estado a mano con PATCH /api/bicicletas/{id}/estado. Los demas cambios de
 * estado no se piden "a mano": salen de flujos de negocio que ademas mueven la bici de lugar.
 *
 * Ciclo de vida completo (sacado del codigo de produccion):
 *   alta (BicicletaService.crear)                 -> DESACTIVADA, en un almacen
 *   DESACTIVADA/EN_REPARACION -> DISPONIBLE         movimiento almacen -> estacion (MovimientoBicisService)
 *   DISPONIBLE -> EN_VIAJE                          el cliente saca la bici (ViajeService.iniciar)
 *   EN_VIAJE -> DISPONIBLE                          devuelve en un anclaje (ViajeService.cerrarEnAnclaje)
 *   EN_VIAJE -> EN_REPARACION/DESACTIVADA           soporte cierra el viaje en un almacen (ViajeService.cerrarEnAlmacen)
 *   DISPONIBLE -> EN_REPARACION                     orden de reparacion (MantenimientoService.abrir)
 *   EN_REPARACION -> DESACTIVADA                    se cierra la orden (MantenimientoService.cerrar)
 *   DISPONIBLE/EN_VIAJE -> DESACTIVADA              movimiento a almacen o bici perdida (OperacionFlotaService)
 *
 * Tabla del cambio MANUAL (este endpoint, BicicletaService.cambiarEstadoEnAlmacen). Solo maneja el
 * ciclo de taller de una bici que esta guardada en un almacen:
 *
 *   desde \ hacia   DISPONIBLE  EN_VIAJE  DESACTIVADA  EN_REPARACION
 *   DISPONIBLE         409        409        409           409      (esta anclada: no esta en un almacen)
 *   EN_VIAJE           409        409        409           409      (la tiene un cliente: no esta en un almacen)
 *   DESACTIVADA        409        409        OK            OK
 *   EN_REPARACION      409        409        OK            OK
 *
 * - DISPONIBLE necesita un anclaje y EN_VIAJE un viaje abierto: a mano no se puede llegar a
 *   ninguno de los dos, hay que usar un movimiento o sacar la bici.
 * - Pedir el estado que ya tiene (DESACTIVADA -> DESACTIVADA) es idempotente: 200 y no cambia nada.
 * - EN_REPARACION -> DESACTIVADA solo vale si la bici no tiene una orden de taller abierta; con orden
 *   abierta da 409 (defecto D-23, en BicicletaServiceTest). Aca el repositorio de ordenes es un mock
 *   sin ordenes, asi que la tabla prueba la maquina de estados sola.
 *
 * Con los 4 estados de hoy son 16 pares: 12 invalidos (409) y 4 validos (200).
 * Los pares invalidos se generan solos: todos los pares del enum menos los de PERMITIDAS. Si se
 * agrega un estado nuevo, entra en la tabla como invalido hasta que alguien lo agregue a PERMITIDAS
 * (y biciEn no compila hasta que se diga como se llega a ese estado).
 *
 * Se prueba por HTTP con MockMvc: controller real, BicicletaService real y el GlobalExceptionHandler
 * real; solo los repositorios son mocks. Asi el 409 que se verifica es el que recibe el cliente.
 */
class TransicionesBicicletaTest {

	/** Transiciones que el endpoint manual acepta. Todo lo demas tiene que dar 409. */
	private static final Map<EstadoBicicleta, Set<EstadoBicicleta>> PERMITIDAS = new EnumMap<>(Map.of(
			EstadoBicicleta.DESACTIVADA, Set.of(EstadoBicicleta.DESACTIVADA, EstadoBicicleta.EN_REPARACION),
			EstadoBicicleta.EN_REPARACION, Set.of(EstadoBicicleta.EN_REPARACION, EstadoBicicleta.DESACTIVADA)));

	private static final long ID = 1L;

	private BicicletaRepository bicicletaRepository;
	private MockMvc mockMvc;
	private Almacen almacen;
	private Anclaje anclaje;

	@BeforeEach
	void setUp() {
		bicicletaRepository = mock(BicicletaRepository.class);
		BicicletaService service = new BicicletaService(bicicletaRepository, mock(AlmacenRepository.class),
				mock(ViajeRepository.class), mock(AuditoriaService.class), mock(OrdenReparacionRepository.class));
		mockMvc = MockMvcBuilders.standaloneSetup(new BicicletaController(service))
				.setControllerAdvice(new GlobalExceptionHandler())
				.build();
		almacen = Datos.almacen(1L);
		anclaje = Datos.anclajeLibre(5L);
	}

	static boolean permitida(EstadoBicicleta desde, EstadoBicicleta hacia) {
		return PERMITIDAS.getOrDefault(desde, Set.of()).contains(hacia);
	}

	static Stream<Arguments> todosLosPares() {
		return Arrays.stream(EstadoBicicleta.values())
				.flatMap(desde -> Arrays.stream(EstadoBicicleta.values()).map(hacia -> Arguments.of(desde, hacia)));
	}

	static Stream<Arguments> invalidas() {
		return todosLosPares().filter(par -> !permitida((EstadoBicicleta) par.get()[0], (EstadoBicicleta) par.get()[1]));
	}

	static Stream<Arguments> validas() {
		return todosLosPares().filter(par -> permitida((EstadoBicicleta) par.get()[0], (EstadoBicicleta) par.get()[1]));
	}

	private Bicicleta nueva() {
		return Datos.conId(new Bicicleta("PB-001", almacen), ID);
	}

	/**
	 * Una bici en el estado pedido y en el lugar donde puede estar, usando los mismos metodos que los
	 * flujos reales. Es un switch expresion sin default: con un estado nuevo en el enum no compila.
	 */
	private Bicicleta biciEn(EstadoBicicleta estado) {
		Bicicleta bici = switch (estado) {
			case DESACTIVADA -> nueva(); // asi nace toda bici: en el almacen
			case EN_REPARACION -> {
				Bicicleta b = nueva();
				b.moverAAlmacen(almacen, EstadoBicicleta.EN_REPARACION);
				yield b;
			}
			case DISPONIBLE -> {
				Bicicleta b = nueva();
				b.anclarEn(anclaje);
				yield b;
			}
			case EN_VIAJE -> {
				Bicicleta b = nueva();
				b.anclarEn(anclaje);
				b.retirarDeAnclaje();
				yield b;
			}
		};
		assertThat(bici.getEstado()).as("preparacion del test").isEqualTo(estado);
		when(bicicletaRepository.findById(ID)).thenReturn(Optional.of(bici));
		return bici;
	}

	private ResultActions pedirEstado(EstadoBicicleta hacia) throws Exception {
		return mockMvc.perform(patch("/api/bicicletas/{id}/estado", ID)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"estado\":\"" + hacia.name() + "\"}"));
	}

	@ParameterizedTest(name = "{0} -> {1} da 409")
	@MethodSource("invalidas")
	void unaTransicionInvalidaDa409YLaBiciNoCambia(EstadoBicicleta desde, EstadoBicicleta hacia) throws Exception {
		Bicicleta bici = biciEn(desde);
		Anclaje anclajeAntes = bici.getAnclaje();
		Almacen almacenAntes = bici.getAlmacen();

		pedirEstado(hacia)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.status").value(409))
				.andExpect(jsonPath("$.detail").isNotEmpty());

		assertThat(bici.getEstado()).isEqualTo(desde);
		assertThat(bici.getAnclaje()).isSameAs(anclajeAntes);
		assertThat(bici.getAlmacen()).isSameAs(almacenAntes);
	}

	@ParameterizedTest(name = "{0} -> {1} se acepta")
	@MethodSource("validas")
	void unaTransicionPermitidaCambiaElEstadoYLaBiciSigueEnElAlmacen(EstadoBicicleta desde, EstadoBicicleta hacia)
			throws Exception {
		Bicicleta bici = biciEn(desde);

		pedirEstado(hacia)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.estado").value(hacia.name()))
				.andExpect(jsonPath("$.almacenId").value(1));

		assertThat(bici.getEstado()).isEqualTo(hacia);
		assertThat(bici.getAlmacen()).isSameAs(almacen);
		assertThat(bici.getAnclaje()).isNull();
	}
}

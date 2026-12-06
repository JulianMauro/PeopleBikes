package com.mediconecta.modulos.flota.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.almacen.entity.Almacen;
import com.mediconecta.modulos.almacen.repository.AlmacenRepository;
import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.flota.dto.BicicletaRequest;
import com.mediconecta.modulos.flota.dto.BicicletaResponse;
import com.mediconecta.modulos.flota.entity.Bicicleta;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;
import com.mediconecta.modulos.mantenimiento.entity.EstadoOrden;
import com.mediconecta.modulos.mantenimiento.repository.OrdenReparacionRepository;
import com.mediconecta.testutil.Datos;

/** Alta, renombre, baja y cambio de estado de las bicis. Las transiciones de estado completas estan en TransicionesBicicletaTest. */
@ExtendWith(MockitoExtension.class)
class BicicletaServiceTest {

	private static final long ADMIN = 99L;

	@Mock
	private BicicletaRepository bicicletaRepository;
	@Mock
	private AlmacenRepository almacenRepository;
	@Mock
	private ViajeRepository viajeRepository;
	@Mock
	private AuditoriaService auditoriaService;
	@Mock
	private OrdenReparacionRepository ordenRepository;

	private BicicletaService service;
	private Almacen almacen;

	@BeforeEach
	void setUp() {
		service = new BicicletaService(bicicletaRepository, almacenRepository, viajeRepository, auditoriaService,
				ordenRepository);
		almacen = Datos.almacen(3L);
	}

	/** Bici recien dada de alta: DESACTIVADA en el almacen 3. */
	private Bicicleta enAlmacen(long id, String codigo) {
		Bicicleta bici = Datos.conId(new Bicicleta(codigo, almacen), id);
		when(bicicletaRepository.findById(id)).thenReturn(Optional.of(bici));
		return bici;
	}

	private static void assertStatus(ThrowingCallable accion, HttpStatus status, String mensaje) {
		assertThatThrownBy(accion)
				.isInstanceOf(ResponseStatusException.class)
				.hasMessageContaining(mensaje)
				.satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(status));
	}

	private void sinAuditoria() {
		verify(auditoriaService, never()).registrar(anyLong(), anyString(), anyString(), anyLong(), anyString());
	}

	// ------------------------------------------------------------------ crear

	@Test
	void unaBiciNuevaEntraDesactivadaEnElAlmacen() {
		when(bicicletaRepository.existsByCodigo("PB-100")).thenReturn(false);
		when(almacenRepository.findById(3L)).thenReturn(Optional.of(almacen));
		when(bicicletaRepository.save(any(Bicicleta.class))).thenAnswer(inv -> Datos.conId(inv.getArgument(0), 100L));

		BicicletaResponse creada = service.crear(new BicicletaRequest("PB-100", 3L));

		assertThat(creada.id()).isEqualTo(100L);
		assertThat(creada.codigo()).isEqualTo("PB-100");
		assertThat(creada.estado()).isEqualTo(EstadoBicicleta.DESACTIVADA);
		assertThat(creada.almacenId()).isEqualTo(3L);
		assertThat(creada.anclajeId()).isNull();
	}

	@Test
	void crearConUnCodigoRepetidoDa409YNoGuarda() {
		when(bicicletaRepository.existsByCodigo("PB-100")).thenReturn(true);

		assertStatus(() -> service.crear(new BicicletaRequest("PB-100", 3L)), HttpStatus.CONFLICT, "ya existe");
		verify(bicicletaRepository, never()).save(any());
	}

	@Test
	void enUnAlmacenLlenoNoEntraUnaBiciNueva() {
		when(almacenRepository.findById(3L)).thenReturn(Optional.of(almacen));
		when(bicicletaRepository.countByAlmacenId(3L)).thenReturn((long) almacen.getCapacidad());

		assertStatus(() -> service.crear(new BicicletaRequest("PB-100", 3L)), HttpStatus.CONFLICT,
				"esta lleno (" + almacen.getCapacidad() + " lugares)");
		verify(bicicletaRepository, never()).save(any());
	}

	@Test
	void elUltimoLugarLibreDelAlmacenSeUsa() {
		when(almacenRepository.findById(3L)).thenReturn(Optional.of(almacen));
		when(bicicletaRepository.countByAlmacenId(3L)).thenReturn(almacen.getCapacidad() - 1L);
		when(bicicletaRepository.save(any(Bicicleta.class))).thenAnswer(inv -> inv.getArgument(0));

		assertThat(service.crear(new BicicletaRequest("PB-100", 3L)).almacenId()).isEqualTo(3L);
	}

	@Test
	void crearEnUnAlmacenInexistenteDa404() {
		when(almacenRepository.findById(9L)).thenReturn(Optional.empty());

		assertStatus(() -> service.crear(new BicicletaRequest("PB-100", 9L)), HttpStatus.NOT_FOUND, "almacen no encontrado");
		verify(bicicletaRepository, never()).save(any());
	}

	// ------------------------------------------------------------------ consultas

	@Test
	void listarDevuelveTodasConSuUbicacion() {
		Bicicleta guardada = Datos.conId(new Bicicleta("PB-1", almacen), 1L);
		Bicicleta anclada = Datos.conId(new Bicicleta("PB-2", almacen), 2L);
		anclada.anclarEn(Datos.anclajeLibre(8L));
		when(bicicletaRepository.findAll()).thenReturn(List.of(guardada, anclada));

		List<BicicletaResponse> lista = service.listar();

		assertThat(lista).extracting(BicicletaResponse::codigo).containsExactly("PB-1", "PB-2");
		assertThat(lista.get(0).almacenId()).isEqualTo(3L);
		assertThat(lista.get(1).anclajeId()).isEqualTo(8L);
		assertThat(lista.get(1).almacenId()).isNull();
		assertThat(lista.get(1).estado()).isEqualTo(EstadoBicicleta.DISPONIBLE);
	}

	@Test
	void obtenerPorIdDevuelveLaBiciOSino404() {
		enAlmacen(1L, "PB-1");
		when(bicicletaRepository.findById(2L)).thenReturn(Optional.empty());

		assertThat(service.obtenerPorId(1L).codigo()).isEqualTo("PB-1");
		assertStatus(() -> service.obtenerPorId(2L), HttpStatus.NOT_FOUND, "bicicleta no encontrada");
	}

	// ------------------------------------------------------------------ renombrar

	@Test
	void renombrarRecortaEspaciosYQuedaAuditado() {
		Bicicleta bici = enAlmacen(1L, "PB-1");
		when(bicicletaRepository.existsByCodigo("PB-9")).thenReturn(false);

		BicicletaResponse renombrada = service.renombrar(ADMIN, 1L, "  PB-9 ");

		assertThat(renombrada.codigo()).isEqualTo("PB-9");
		assertThat(bici.getCodigo()).isEqualTo("PB-9");
		verify(auditoriaService).registrar(ADMIN, "RENOMBRAR_BICICLETA", "BICICLETA", 1L, "PB-1 pasa a PB-9");
	}

	@Test
	void renombrarAUnCodigoDeOtraBiciDa409YNoCambiaNada() {
		Bicicleta bici = enAlmacen(1L, "PB-1");
		when(bicicletaRepository.existsByCodigo("PB-2")).thenReturn(true);

		assertStatus(() -> service.renombrar(ADMIN, 1L, "PB-2"), HttpStatus.CONFLICT, "ya existe");
		assertThat(bici.getCodigo()).isEqualTo("PB-1");
		sinAuditoria();
	}

	/** Guardar con el mismo codigo no es un duplicado (la unica que lo tiene es ella misma). */
	@Test
	void renombrarConElMismoCodigoNoChequeaDuplicados() {
		Bicicleta bici = enAlmacen(1L, "PB-1");

		service.renombrar(ADMIN, 1L, "PB-1 ");

		assertThat(bici.getCodigo()).isEqualTo("PB-1");
		verify(bicicletaRepository, never()).existsByCodigo(any());
	}

	@Test
	void renombrarUnaBiciInexistenteDa404() {
		when(bicicletaRepository.findById(5L)).thenReturn(Optional.empty());

		assertStatus(() -> service.renombrar(ADMIN, 5L, "PB-9"), HttpStatus.NOT_FOUND, "bicicleta no encontrada");
	}

	// ------------------------------------------------------------------ eliminar

	@Test
	void seBorraUnaBiciCargadaPorErrorYQuedaAuditado() {
		Bicicleta bici = enAlmacen(1L, "PB-1");
		when(viajeRepository.existsByBicicletaId(1L)).thenReturn(false);

		service.eliminar(ADMIN, 1L);

		// flush despues de delete: si la base rechaza el borrado, el error salta aca y no al commit.
		InOrder orden = inOrder(bicicletaRepository, auditoriaService);
		orden.verify(bicicletaRepository).delete(bici);
		orden.verify(bicicletaRepository).flush();
		orden.verify(auditoriaService).registrar(ADMIN, "ELIMINAR_BICICLETA", "BICICLETA", 1L, "Bicicleta PB-1 eliminada");
	}

	@Test
	void unaBiciAncladaNoSeBorra() {
		Bicicleta bici = enAlmacen(1L, "PB-1");
		bici.anclarEn(Datos.anclajeLibre(8L));

		assertStatus(() -> service.eliminar(ADMIN, 1L), HttpStatus.CONFLICT, "tiene que estar en un almacen");
		verify(bicicletaRepository, never()).delete(any());
		sinAuditoria();
	}

	/** Defensa extra: aunque figure en un almacen, si esta EN_VIAJE no se borra. */
	@Test
	void unaBiciEnViajeNoSeBorraAunqueFigureEnUnAlmacen() {
		Bicicleta bici = enAlmacen(1L, "PB-1");
		bici.moverAAlmacen(almacen, EstadoBicicleta.EN_VIAJE);

		assertStatus(() -> service.eliminar(ADMIN, 1L), HttpStatus.CONFLICT, "tiene que estar en un almacen");
		verify(bicicletaRepository, never()).delete(any());
	}

	@Test
	void unaBiciQueYaHizoViajesNoSeBorra() {
		enAlmacen(1L, "PB-1");
		when(viajeRepository.existsByBicicletaId(1L)).thenReturn(true);

		assertStatus(() -> service.eliminar(ADMIN, 1L), HttpStatus.CONFLICT, "ya hizo viajes");
		verify(bicicletaRepository, never()).delete(any());
		sinAuditoria();
	}

	@Test
	void siLaBaseRechazaElBorradoPorHistorialDa409() {
		Bicicleta bici = enAlmacen(1L, "PB-1");
		when(viajeRepository.existsByBicicletaId(1L)).thenReturn(false);
		doThrow(new DataIntegrityViolationException("fk movimiento_bici_item")).when(bicicletaRepository).flush();

		assertStatus(() -> service.eliminar(ADMIN, 1L), HttpStatus.CONFLICT, "tiene historial");
		verify(bicicletaRepository).delete(bici);
		sinAuditoria();
	}

	@Test
	void eliminarUnaBiciInexistenteDa404() {
		when(bicicletaRepository.findById(5L)).thenReturn(Optional.empty());

		assertStatus(() -> service.eliminar(ADMIN, 5L), HttpStatus.NOT_FOUND, "bicicleta no encontrada");
	}

	// ------------------------------------------------------------------ cambiarEstadoEnAlmacen

	@Test
	void mandarAlTallerUnaBiciDelAlmacenNoLaMueveNiReiniciaSuAntiguedadAhi() {
		Bicicleta bici = enAlmacen(1L, "PB-1");
		Instant llegada = Instant.now().minus(Duration.ofDays(10));
		ReflectionTestUtils.setField(bici, "ubicacionDesde", llegada);

		BicicletaResponse respuesta = service.cambiarEstadoEnAlmacen(1L, EstadoBicicleta.EN_REPARACION);

		assertThat(respuesta.estado()).isEqualTo(EstadoBicicleta.EN_REPARACION);
		assertThat(respuesta.almacenId()).isEqualTo(3L);
		assertThat(bici.getAlmacen()).isSameAs(almacen);
		assertThat(bici.getUbicacionDesde()).isEqualTo(llegada);
	}

	@ParameterizedTest(name = "pedir {0} para una bici del almacen da 409")
	@EnumSource(value = EstadoBicicleta.class, names = { "DISPONIBLE", "EN_VIAJE" })
	void desdeElAlmacenNoSePasaAMano(EstadoBicicleta destino) {
		Bicicleta bici = enAlmacen(1L, "PB-1");

		assertStatus(() -> service.cambiarEstadoEnAlmacen(1L, destino), HttpStatus.CONFLICT,
				"transicion invalida de DESACTIVADA a " + destino);
		assertThat(bici.getEstado()).isEqualTo(EstadoBicicleta.DESACTIVADA);
	}

	@Test
	void unaBiciConSuOrdenDeReparacionAbiertaNoSeDesactivaAMano() {
		// Defecto D-23: pasarla a DESACTIVADA a mano dejaba la orden abierta para siempre.
		Bicicleta bici = enAlmacen(1L, "PB-1");
		bici.moverAAlmacen(almacen, EstadoBicicleta.EN_REPARACION);
		when(ordenRepository.existsByBicicletaIdAndEstado(1L, EstadoOrden.ABIERTA)).thenReturn(true);

		assertStatus(() -> service.cambiarEstadoEnAlmacen(1L, EstadoBicicleta.DESACTIVADA), HttpStatus.CONFLICT,
				"orden de reparacion abierta");
		assertThat(bici.getEstado()).isEqualTo(EstadoBicicleta.EN_REPARACION);
	}

	@Test
	void unaBiciEnReparacionSinOrdenAbiertaSeDesactivaAMano() {
		Bicicleta bici = enAlmacen(1L, "PB-1");
		bici.moverAAlmacen(almacen, EstadoBicicleta.EN_REPARACION);
		when(ordenRepository.existsByBicicletaIdAndEstado(1L, EstadoOrden.ABIERTA)).thenReturn(false);

		assertThat(service.cambiarEstadoEnAlmacen(1L, EstadoBicicleta.DESACTIVADA).estado())
				.isEqualTo(EstadoBicicleta.DESACTIVADA);
	}

	@Test
	void unaBiciAncladaNoCambiaDeEstadoAMano() {
		Bicicleta bici = enAlmacen(1L, "PB-1");
		bici.anclarEn(Datos.anclajeLibre(8L));

		assertStatus(() -> service.cambiarEstadoEnAlmacen(1L, EstadoBicicleta.EN_REPARACION), HttpStatus.CONFLICT,
				"debe estar en un almacen");
		assertThat(bici.getEstado()).isEqualTo(EstadoBicicleta.DISPONIBLE);
	}

	@Test
	void cambiarElEstadoDeUnaBiciInexistenteDa404() {
		when(bicicletaRepository.findById(5L)).thenReturn(Optional.empty());

		assertStatus(() -> service.cambiarEstadoEnAlmacen(5L, EstadoBicicleta.EN_REPARACION), HttpStatus.NOT_FOUND,
				"bicicleta no encontrada");
	}

	@Test
	void elAltaGuardaLaBiciQueArma() {
		when(almacenRepository.findById(3L)).thenReturn(Optional.of(almacen));
		when(bicicletaRepository.save(any(Bicicleta.class))).thenAnswer(inv -> inv.getArgument(0));

		service.crear(new BicicletaRequest("PB-7", 3L));

		ArgumentCaptor<Bicicleta> guardada = ArgumentCaptor.forClass(Bicicleta.class);
		verify(bicicletaRepository).save(guardada.capture());
		assertThat(guardada.getValue().getCodigo()).isEqualTo("PB-7");
		assertThat(guardada.getValue().getAlmacen()).isSameAs(almacen);
		assertThat(guardada.getValue().getAnclaje()).isNull();
	}
}

package com.mediconecta.modulos.almacen.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.almacen.dto.AlmacenRequest;
import com.mediconecta.modulos.almacen.dto.AlmacenResponse;
import com.mediconecta.modulos.almacen.entity.Almacen;
import com.mediconecta.modulos.almacen.repository.AlmacenRepository;
import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.testutil.Datos;

/**
 * Unit test de AlmacenService: repositorios y auditoria mockeados. Lo importante son las dos
 * reglas de negocio: la capacidad no baja de las bicis que hay adentro, y solo se borra un
 * almacen vacio y sin historial.
 */
@ExtendWith(MockitoExtension.class)
class AlmacenServiceTest {

	private static final long ADMIN = 99L;

	@Mock
	private AlmacenRepository almacenRepository;
	@Mock
	private BicicletaRepository bicicletaRepository;
	@Mock
	private AuditoriaService auditoriaService;

	private AlmacenService almacenService;

	private Almacen deposito;

	@BeforeEach
	void setUp() {
		almacenService = new AlmacenService(almacenRepository, bicicletaRepository, auditoriaService);
		deposito = Datos.conId(new Almacen("Deposito Norte", "Calle 1", 20), 5L);
	}

	// ---------------------------------------------------------------- crear

	@Test
	void crearGuardaElAlmacenYDejaAuditoriaConSusLugares() {
		when(almacenRepository.save(any(Almacen.class))).thenAnswer(inv -> Datos.conId(inv.getArgument(0), 7L));

		AlmacenResponse response = almacenService.crear(ADMIN, new AlmacenRequest("Deposito Sur", "Calle 2", 30));

		assertThat(response).isEqualTo(new AlmacenResponse(7L, "Deposito Sur", "Calle 2", 30));
		verify(auditoriaService).registrar(ADMIN, "CREAR_ALMACEN", "ALMACEN", 7L,
				"Almacen \"Deposito Sur\" con 30 lugares");
	}

	// ---------------------------------------------------------------- actualizar

	@Test
	void actualizarConCapacidadMenorALasBicisAdentroDevuelve409YNoCambiaNada() {
		when(almacenRepository.findById(5L)).thenReturn(Optional.of(deposito));
		when(bicicletaRepository.countByAlmacenId(5L)).thenReturn(10L);

		assertStatus(() -> almacenService.actualizar(ADMIN, 5L, new AlmacenRequest("Otro", "Otra", 9)),
				HttpStatus.CONFLICT, "tiene 10 bicis");

		assertThat(deposito.getCapacidad()).isEqualTo(20);
		assertThat(deposito.getNombre()).isEqualTo("Deposito Norte");
		verifyNoInteractions(auditoriaService);
	}

	/** Limite: con 10 bicis adentro, 10 lugares alcanzan (el almacen queda justo lleno). */
	@ParameterizedTest
	@ValueSource(ints = { 10, 11, 50 })
	void actualizarAceptaCapacidadIgualOMayorALasBicisAdentro(int capacidad) {
		when(almacenRepository.findById(5L)).thenReturn(Optional.of(deposito));
		when(bicicletaRepository.countByAlmacenId(5L)).thenReturn(10L);

		AlmacenResponse response = almacenService.actualizar(ADMIN, 5L,
				new AlmacenRequest("Deposito Renovado", "Calle 3", capacidad));

		assertThat(response).isEqualTo(new AlmacenResponse(5L, "Deposito Renovado", "Calle 3", capacidad));
		assertThat(deposito.getCapacidad()).isEqualTo(capacidad);
		verify(auditoriaService).registrar(ADMIN, "EDITAR_ALMACEN", "ALMACEN", 5L,
				"Almacen \"Deposito Renovado\" editado");
	}

	@Test
	void actualizarUnAlmacenInexistenteDevuelve404() {
		when(almacenRepository.findById(5L)).thenReturn(Optional.empty());

		assertStatus(() -> almacenService.actualizar(ADMIN, 5L, new AlmacenRequest("Otro", "Otra", 9)),
				HttpStatus.NOT_FOUND, "almacen no encontrado");

		verifyNoInteractions(bicicletaRepository, auditoriaService);
	}

	// ---------------------------------------------------------------- eliminar

	@Test
	void eliminarUnAlmacenVacioLoBorraHaceFlushYDejaAuditoria() {
		when(almacenRepository.findById(5L)).thenReturn(Optional.of(deposito));
		when(bicicletaRepository.countByAlmacenId(5L)).thenReturn(0L);

		almacenService.eliminar(ADMIN, 5L);

		// El flush va despues del delete: es lo que hace saltar la FK de los movimientos aca adentro.
		InOrder orden = inOrder(almacenRepository, auditoriaService);
		orden.verify(almacenRepository).delete(deposito);
		orden.verify(almacenRepository).flush();
		orden.verify(auditoriaService).registrar(ADMIN, "ELIMINAR_ALMACEN", "ALMACEN", 5L,
				"Almacen \"Deposito Norte\" eliminado");
	}

	/** Con una sola bici adentro ya no se puede borrar (limite del "> 0"). */
	@ParameterizedTest
	@ValueSource(longs = { 1, 3 })
	void eliminarUnAlmacenConBicisDevuelve409YNoBorra(long bicisAdentro) {
		when(almacenRepository.findById(5L)).thenReturn(Optional.of(deposito));
		when(bicicletaRepository.countByAlmacenId(5L)).thenReturn(bicisAdentro);

		assertStatus(() -> almacenService.eliminar(ADMIN, 5L), HttpStatus.CONFLICT, "tiene bicis");

		verify(almacenRepository, never()).delete(any());
		verifyNoInteractions(auditoriaService);
	}

	@Test
	void eliminarUnAlmacenConHistorialDeMovimientosDevuelve409SinAuditar() {
		when(almacenRepository.findById(5L)).thenReturn(Optional.of(deposito));
		when(bicicletaRepository.countByAlmacenId(5L)).thenReturn(0L);
		doThrow(new DataIntegrityViolationException("fk movimiento_bicis")).when(almacenRepository).flush();

		assertStatus(() -> almacenService.eliminar(ADMIN, 5L), HttpStatus.CONFLICT, "historial de movimientos");

		verify(auditoriaService, never()).registrar(anyLong(), anyString(), anyString(), anyLong(), anyString());
	}

	@Test
	void eliminarUnAlmacenInexistenteDevuelve404() {
		when(almacenRepository.findById(5L)).thenReturn(Optional.empty());

		assertStatus(() -> almacenService.eliminar(ADMIN, 5L), HttpStatus.NOT_FOUND, "almacen no encontrado");

		verify(almacenRepository, never()).delete(any());
	}

	// ---------------------------------------------------------------- consultas

	@Test
	void listarSinAlmacenesDevuelveListaVacia() {
		when(almacenRepository.findAll()).thenReturn(List.of());

		assertThat(almacenService.listar()).isEmpty();
	}

	@Test
	void listarMapeaCadaAlmacen() {
		Almacen otro = Datos.conId(new Almacen("Deposito Sur", "Calle 2", 8), 6L);
		when(almacenRepository.findAll()).thenReturn(List.of(deposito, otro));

		assertThat(almacenService.listar()).containsExactly(
				new AlmacenResponse(5L, "Deposito Norte", "Calle 1", 20),
				new AlmacenResponse(6L, "Deposito Sur", "Calle 2", 8));
	}

	@Test
	void obtenerPorIdDevuelveElAlmacen() {
		when(almacenRepository.findById(5L)).thenReturn(Optional.of(deposito));

		assertThat(almacenService.obtenerPorId(5L)).isEqualTo(new AlmacenResponse(5L, "Deposito Norte", "Calle 1", 20));
	}

	@Test
	void obtenerPorIdInexistenteDevuelve404() {
		when(almacenRepository.findById(eq(404L))).thenReturn(Optional.empty());

		assertStatus(() -> almacenService.obtenerPorId(404L), HttpStatus.NOT_FOUND, "almacen no encontrado");
	}

	private static void assertStatus(ThrowingCallable accion, HttpStatus status, String mensaje) {
		assertThatThrownBy(accion)
				.isInstanceOfSatisfying(ResponseStatusException.class,
						e -> assertThat(e.getStatusCode()).isEqualTo(status))
				.hasMessageContaining(mensaje);
	}
}

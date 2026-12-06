package com.mediconecta.modulos.monitoreo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mediconecta.modulos.monitoreo.dto.UsuariosActivosResponse;
import com.mediconecta.modulos.monitoreo.entity.RegistroUsuariosActivos;
import com.mediconecta.modulos.monitoreo.repository.RegistroUsuariosActivosRepository;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;

/** Contador en vivo de usuarios en viaje y su foto horaria. */
@ExtendWith(MockitoExtension.class)
class UsuariosActivosServiceTest {

	@Mock
	private RegistroUsuariosActivosRepository registroRepository;
	@Mock
	private ViajeRepository viajeRepository;

	private UsuariosActivosService service;

	@BeforeEach
	void setUp() {
		service = new UsuariosActivosService(registroRepository, viajeRepository);
	}

	@Test
	void alArrancarElContadorEmpiezaEnLosViajesQueYaEstabanEnCurso() {
		when(viajeRepository.countByFechaFinIsNull()).thenReturn(5L);

		service.inicializar();

		assertThat(service.obtenerActual().cantidad()).isEqualTo(5);
	}

	@ParameterizedTest(name = "arranca en {0}, +{1}, -{2} -> {3}")
	@CsvSource({
			"0, 1, 0, 1",
			"0, 3, 1, 2",
			"2, 0, 2, 0",
			// Nunca baja de 0, aunque lleguen mas finales que inicios (ej. viajes de antes de un reinicio).
			"0, 0, 1, 0",
			"1, 0, 3, 0",
			"0, 2, 5, 0" })
	void sumaAlIniciarRestaAlFinalizarYNuncaBajaDeCero(long enCurso, int inicios, int finales, int esperado) {
		when(viajeRepository.countByFechaFinIsNull()).thenReturn(enCurso);
		service.inicializar();

		IntStream.range(0, inicios).forEach(i -> service.incrementar());
		IntStream.range(0, finales).forEach(i -> service.decrementar());

		assertThat(service.obtenerActual().cantidad()).isEqualTo(esperado);
	}

	@Test
	void despuesDeTocarCeroVuelveASumarNormalmente() {
		service.decrementar();
		service.incrementar();

		assertThat(service.obtenerActual().cantidad()).isEqualTo(1);
	}

	@Test
	void elContadorNoPierdeCuentasConViajesSimultaneos() throws Exception {
		// 8 hilos a la vez, como varios usuarios desbloqueando bicis en el mismo instante.
		enParalelo(1000, service::incrementar);
		enParalelo(400, service::decrementar);

		assertThat(service.obtenerActual().cantidad()).isEqualTo(600);
	}

	private static void enParalelo(int veces, Runnable tarea) throws InterruptedException {
		ExecutorService hilos = Executors.newFixedThreadPool(8);
		IntStream.range(0, veces).forEach(i -> hilos.submit(tarea));
		hilos.shutdown();
		assertThat(hilos.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
	}

	@Test
	void elValorActualLlevaLaHoraDeLaLectura() {
		Instant antes = Instant.now();

		UsuariosActivosResponse actual = service.obtenerActual();

		assertThat(actual.timestamp()).isBetween(antes, Instant.now());
	}

	@Test
	void laFotoHorariaGuardaElValorDelContadorEnEseMomento() {
		service.incrementar();
		service.incrementar();
		service.incrementar();
		Instant antes = Instant.now();

		service.guardarSnapshot();

		ArgumentCaptor<RegistroUsuariosActivos> foto = ArgumentCaptor.forClass(RegistroUsuariosActivos.class);
		verify(registroRepository).save(foto.capture());
		assertThat(foto.getValue().getCantidad()).isEqualTo(3);
		assertThat(foto.getValue().getTimestamp()).isBetween(antes, Instant.now());
	}

	@Test
	void elHistorialDevuelveLasFotosEnElOrdenDelRepositorio() {
		Instant hace1h = Instant.parse("2026-11-20T14:00:00Z");
		Instant hace2h = Instant.parse("2026-11-20T13:00:00Z");
		when(registroRepository.findAllByOrderByTimestampDesc())
				.thenReturn(List.of(new RegistroUsuariosActivos(7, hace1h), new RegistroUsuariosActivos(4, hace2h)));

		assertThat(service.listarHistorial()).containsExactly(new UsuariosActivosResponse(7, hace1h),
				new UsuariosActivosResponse(4, hace2h));
	}
}

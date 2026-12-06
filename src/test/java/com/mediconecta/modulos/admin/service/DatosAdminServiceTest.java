package com.mediconecta.modulos.admin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import com.mediconecta.modulos.admin.dto.AdminDto.SuscripcionAdminResponse;
import com.mediconecta.modulos.admin.dto.AdminDto.ViajeAdminResponse;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.viaje.entity.Viaje;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;
import com.mediconecta.testutil.Datos;

/**
 * Paginado y armado de filas de las tablas globales. Los filtros (Specification) se prueban
 * contra una base real en DatosAdminListadoTest: un mock del CriteriaBuilder no diria nada util.
 */
@ExtendWith(MockitoExtension.class)
class DatosAdminServiceTest {

	@Mock
	private ViajeRepository viajeRepository;
	@Mock
	private SuscripcionUsuarioRepository suscripcionRepository;

	private DatosAdminService service;
	private final Usuario cliente = Datos.cliente(10L);

	@BeforeEach
	void setUp() {
		service = new DatosAdminService(viajeRepository, suscripcionRepository);
	}

	/** La pagina nunca es negativa y el tamano queda entre 1 y 200, para que nadie pida la tabla entera. */
	@ParameterizedTest(name = "pagina={0}, tamano={1} -> pagina {2}, tamano {3}")
	@CsvSource({
			"0, 25, 0, 25",
			"-3, 25, 0, 25",
			"2, 0, 2, 1",
			"0, -5, 0, 1",
			"1, 1, 1, 1",
			"0, 200, 0, 200",
			"0, 201, 0, 200",
			"0, 5000, 0, 200" })
	@SuppressWarnings("unchecked")
	void elPaginadoDeViajesSeAcotaYOrdenaDelMasNuevoAlMasViejo(int pagina, int tamano, int paginaEsperada,
			int tamanoEsperado) {
		when(viajeRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());

		service.viajes(null, null, null, null, null, pagina, tamano);

		ArgumentCaptor<Pageable> pedido = ArgumentCaptor.forClass(Pageable.class);
		verify(viajeRepository).findAll(any(Specification.class), pedido.capture());
		assertThat(pedido.getValue().getPageNumber()).isEqualTo(paginaEsperada);
		assertThat(pedido.getValue().getPageSize()).isEqualTo(tamanoEsperado);
		assertThat(pedido.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "fechaInicio", "id"));
	}

	@ParameterizedTest(name = "pagina={0}, tamano={1} -> pagina {2}, tamano {3}")
	@CsvSource({ "-1, 0, 0, 1", "3, 201, 3, 200" })
	@SuppressWarnings("unchecked")
	void elPaginadoDeSuscripcionesUsaLasMismasCotas(int pagina, int tamano, int paginaEsperada, int tamanoEsperado) {
		when(suscripcionRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());

		service.suscripciones(null, null, pagina, tamano);

		ArgumentCaptor<Pageable> pedido = ArgumentCaptor.forClass(Pageable.class);
		verify(suscripcionRepository).findAll(any(Specification.class), pedido.capture());
		assertThat(pedido.getValue().getPageNumber()).isEqualTo(paginaEsperada);
		assertThat(pedido.getValue().getPageSize()).isEqualTo(tamanoEsperado);
		assertThat(pedido.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "fechaInicio", "id"));
	}

	@Test
	@SuppressWarnings("unchecked")
	void cadaViajeDeLaPaginaSeConvierteEnUnaFila() {
		Viaje viaje = Datos.viajeEnCurso(7L, cliente, 10);
		when(viajeRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(viaje)));

		Page<ViajeAdminResponse> pagina = service.viajes(true, null, null, null, null, 0, 25);

		assertThat(pagina.getContent()).extracting(ViajeAdminResponse::id).containsExactly(7L);
	}

	@Test
	void unViajeEnCursoNoTieneDestinoTodavia() {
		ViajeAdminResponse fila = DatosAdminService.aViaje(Datos.viajeEnCurso(7L, cliente, 10));

		assertThat(fila.enCurso()).isTrue();
		assertThat(fila.destino()).isEqualTo("—");
		assertThat(fila.origen()).isEqualTo("Plaza de Mayo · dock 100");
		assertThat(fila.usuarioId()).isEqualTo(10L);
		assertThat(fila.usuarioEmail()).isEqualTo("juana10@ejemplo.com");
		assertThat(fila.bicicletaCodigo()).isEqualTo("PB-001");
		assertThat(fila.plan()).isEqualTo("Pase diario");
		assertThat(fila.fechaFin()).isNull();
		assertThat(fila.duracionMinutos()).isEqualTo(10);
	}

	@Test
	void unViajeCerradoEnUnDockMuestraLaEstacionYElNumero() {
		Viaje viaje = Datos.viajeEnCurso(7L, cliente, 45);
		viaje.cerrar(Datos.anclajeLibre(5L), viaje.getFechaInicio().plus(Duration.ofMinutes(45)), true);

		ViajeAdminResponse fila = DatosAdminService.aViaje(viaje);

		assertThat(fila.enCurso()).isFalse();
		assertThat(fila.destino()).isEqualTo("Plaza de Mayo · dock 5");
		assertThat(fila.duracionMinutos()).isEqualTo(45);
		// El plan permite 30 minutos: se paso, pero soporte le condono el exceso.
		assertThat(fila.excedioTiempo()).isTrue();
		assertThat(fila.excesoCondonado()).isTrue();
	}

	@Test
	void unViajeCerradoSinDockEsQueLaBiciFueAUnAlmacen() {
		Viaje viaje = Datos.viajeEnCurso(7L, cliente, 10);
		viaje.cerrar(null, Instant.now(), false);

		ViajeAdminResponse fila = DatosAdminService.aViaje(viaje);

		assertThat(fila.destino()).isEqualTo("almacén");
		assertThat(fila.excedioTiempo()).isFalse();
		assertThat(fila.excesoCondonado()).isFalse();
	}

	static Stream<Arguments> suscripciones() {
		Usuario cliente = Datos.cliente(10L);
		Instant ahora = Instant.now();
		SuscripcionUsuario activaEnFecha = new SuscripcionUsuario(cliente, Datos.membresia(), ahora.minus(Duration.ofDays(1)),
				ahora.plus(Duration.ofDays(1)));
		SuscripcionUsuario activaSinFin = new SuscripcionUsuario(cliente, Datos.membresia(), ahora.minus(Duration.ofDays(1)),
				null);
		SuscripcionUsuario activaYaTerminada = new SuscripcionUsuario(cliente, Datos.membresia(),
				ahora.minus(Duration.ofDays(31)), ahora.minus(Duration.ofMinutes(1)));
		SuscripcionUsuario vencida = new SuscripcionUsuario(cliente, Datos.membresia(), ahora.minus(Duration.ofDays(1)),
				ahora.plus(Duration.ofDays(1)));
		vencida.vencer();
		SuscripcionUsuario cancelada = new SuscripcionUsuario(cliente, Datos.membresia(), ahora.minus(Duration.ofDays(1)),
				ahora.plus(Duration.ofDays(1)));
		cancelada.cancelar();
		return Stream.of(
				Arguments.of("ACTIVA y en fecha", activaEnFecha, true),
				Arguments.of("ACTIVA sin fecha de fin", activaSinFin, true),
				Arguments.of("ACTIVA pero ya terminada", activaYaTerminada, false),
				Arguments.of("VENCIDA", vencida, false),
				Arguments.of("CANCELADA", cancelada, false));
	}

	@ParameterizedTest(name = "{0} -> vigente {2}")
	@MethodSource("suscripciones")
	void unaSuscripcionEsVigenteSiEstaActivaYNoTermino(String caso, SuscripcionUsuario suscripcion, boolean vigente) {
		SuscripcionAdminResponse fila = DatosAdminService.aSuscripcion(suscripcion);

		assertThat(fila.vigente()).isEqualTo(vigente);
		assertThat(fila.usuarioEmail()).isEqualTo("juana10@ejemplo.com");
		assertThat(fila.plan()).isEqualTo("Pase diario");
		assertThat(fila.estado()).isEqualTo(suscripcion.getEstado());
	}
}

package com.mediconecta.modulos.auditoria.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import com.mediconecta.modulos.auditoria.dto.RegistroAuditoriaResponse;
import com.mediconecta.modulos.auditoria.entity.RegistroAuditoria;
import com.mediconecta.modulos.auditoria.repository.RegistroAuditoriaRepository;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.testutil.Datos;

/**
 * El registro de auditoria: quien hizo que, sobre que y por que. Lo que se guarda se mira con
 * un ArgumentCaptor sobre repository.save, porque el service no devuelve nada.
 */
@ExtendWith(MockitoExtension.class)
class AuditoriaServiceTest {

	@Mock
	private RegistroAuditoriaRepository repository;
	@Mock
	private UsuarioRepository usuarioRepository;

	private AuditoriaService service;

	@BeforeEach
	void setUp() {
		service = new AuditoriaService(repository, usuarioRepository);
	}

	// ------------------------------------------------------------------ registrar

	@Test
	void registrarGuardaQuienQueSobreQueYPorQueConElEmailDelAdmin() {
		when(usuarioRepository.findById(99L)).thenReturn(Optional.of(Datos.admin(99L)));
		Instant antes = Instant.now();

		service.registrar(99L, "CERRAR_VIAJE", "VIAJE", 7L, "Viaje #7 cerrado a mano", "el dock no trababa");

		RegistroAuditoria r = guardado();
		assertThat(r.getAdminId()).isEqualTo(99L);
		assertThat(r.getAdminEmail()).isEqualTo("ana99@ejemplo.com");
		assertThat(r.getAccion()).isEqualTo("CERRAR_VIAJE");
		assertThat(r.getEntidad()).isEqualTo("VIAJE");
		assertThat(r.getEntidadId()).isEqualTo(7L);
		assertThat(r.getDetalle()).isEqualTo("Viaje #7 cerrado a mano");
		assertThat(r.getMotivo()).isEqualTo("el dock no trababa");
		assertThat(r.getFecha()).isBetween(antes, Instant.now());
	}

	@Test
	void sinAdminNoSeBuscaNingunUsuarioYElEmailQuedaVacio() {
		service.registrar(null, "IMPORTAR", "MIGRACION", null, "importacion", "carga inicial");

		RegistroAuditoria r = guardado();
		assertThat(r.getAdminId()).isNull();
		assertThat(r.getAdminEmail()).isNull();
		verifyNoInteractions(usuarioRepository);
	}

	@Test
	void siElAdminYaNoExisteSeGuardaIgualConSuIdYSinEmail() {
		when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

		service.registrar(99L, "EDITAR_PLAN", "PLAN", 1L, "precio", "motivo");

		RegistroAuditoria r = guardado();
		assertThat(r.getAdminId()).isEqualTo(99L);
		assertThat(r.getAdminEmail()).isNull();
	}

	@Test
	void laVersionSinMotivoGuardaElMotivoEnNull() {
		when(usuarioRepository.findById(99L)).thenReturn(Optional.of(Datos.admin(99L)));

		service.registrar(99L, "CREAR_CUPON", "CUPON", 4L, "Cupon VERANO10 creado");

		RegistroAuditoria r = guardado();
		assertThat(r.getMotivo()).isNull();
		assertThat(r.getAdminEmail()).isEqualTo("ana99@ejemplo.com");
		assertThat(r.getDetalle()).isEqualTo("Cupon VERANO10 creado");
	}

	@Test
	void lasTareasAutomaticasQuedanAnotadasComoSistema() {
		service.registrarSistema("VENCER_SUSCRIPCION", "SUSCRIPCION", 3L, "Suscripcion #3 vencida");

		RegistroAuditoria r = guardado();
		assertThat(r.getAdminId()).isNull();
		assertThat(r.getAdminEmail()).isEqualTo("sistema");
		assertThat(r.getAccion()).isEqualTo("VENCER_SUSCRIPCION");
		assertThat(r.getEntidadId()).isEqualTo(3L);
		assertThat(r.getMotivo()).isNull();
		verifyNoInteractions(usuarioRepository);
	}

	/** Las columnas miden 600 (detalle) y 300 (motivo): lo que sobra se corta y se marca con "...". */
	@ParameterizedTest(name = "detalle de {0} caracteres -> {1}")
	@CsvSource({ "1, 1", "599, 599", "600, 600", "601, 600", "5000, 600" })
	void unDetalleLargoSeRecortaAlTamanoDeLaColumna(int largo, int guardado) {
		String detalle = "d".repeat(largo);

		service.registrar(null, "ACCION", "ENTIDAD", 1L, detalle, null);

		String r = guardado().getDetalle();
		assertThat(r).hasSize(guardado);
		if (largo > 600) {
			assertThat(r).startsWith("d".repeat(597)).endsWith("...");
		} else {
			assertThat(r).isEqualTo(detalle);
		}
	}

	@ParameterizedTest(name = "motivo de {0} caracteres -> {1}")
	@CsvSource({ "300, 300", "301, 300" })
	void unMotivoLargoSeRecortaA300(int largo, int guardado) {
		service.registrar(null, "ACCION", "ENTIDAD", 1L, "detalle", "m".repeat(largo));

		assertThat(guardado().getMotivo()).hasSize(guardado).endsWith(largo > 300 ? "..." : "m");
	}

	// ------------------------------------------------------------------ buscar

	@ParameterizedTest(name = "filtro [{0}] no filtra")
	@NullAndEmptySource
	@ValueSource(strings = { "   ", "\t" })
	void unFiltroVacioOEnBlancoSeMandaComoNullParaQueNoFiltre(String vacio) {
		when(repository.buscar(any(), any(), any(), any(), any())).thenReturn(Page.empty());

		service.buscar(vacio, vacio, null, vacio, 0, 50);

		verify(repository).buscar(isNull(), isNull(), isNull(), isNull(), any(Pageable.class));
	}

	@Test
	void losFiltrosLleganRecortadosAlRepositorio() {
		when(repository.buscar(any(), any(), any(), any(), any())).thenReturn(Page.empty());

		service.buscar("  PAGO ", " CONFIRMAR_PAGO", 3L, " juana ", 0, 50);

		verify(repository).buscar(eq("PAGO"), eq("CONFIRMAR_PAGO"), eq(3L), eq("juana"), any(Pageable.class));
	}

	@ParameterizedTest(name = "pagina={0}, tamano={1} -> pagina {2}, tamano {3}")
	@CsvSource({ "0, 50, 0, 50", "-1, 50, 0, 50", "0, 0, 0, 1", "4, -3, 4, 1", "0, 200, 0, 200", "0, 201, 0, 200" })
	void elPaginadoSeAcotaEntreUnoYDoscientos(int pagina, int tamano, int paginaEsperada, int tamanoEsperado) {
		when(repository.buscar(any(), any(), any(), any(), any())).thenReturn(Page.empty());

		service.buscar(null, null, null, null, pagina, tamano);

		verify(repository).buscar(null, null, null, null, PageRequest.of(paginaEsperada, tamanoEsperado));
	}

	@Test
	void cadaRegistroSeDevuelveConTodosSusDatos() {
		RegistroAuditoria registro = Datos.conId(new RegistroAuditoria(99L, "ana99@ejemplo.com", "ANULAR_STRIKE",
				"STRIKE", 5L, "Strike anulado", "fallo del anclaje"), 21L);
		Instant fecha = Instant.parse("2026-11-20T15:00:00Z");
		ReflectionTestUtils.setField(registro, "fecha", fecha);
		when(repository.buscar(any(), any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of(registro)));

		List<RegistroAuditoriaResponse> filas = service.buscar(null, null, null, null, 0, 50).getContent();

		assertThat(filas).containsExactly(new RegistroAuditoriaResponse(21L, fecha, "ana99@ejemplo.com", "ANULAR_STRIKE",
				"STRIKE", 5L, "Strike anulado", "fallo del anclaje"));
		verify(usuarioRepository, never()).findById(anyLong());
	}

	private RegistroAuditoria guardado() {
		ArgumentCaptor<RegistroAuditoria> captor = ArgumentCaptor.forClass(RegistroAuditoria.class);
		verify(repository).save(captor.capture());
		return captor.getValue();
	}
}

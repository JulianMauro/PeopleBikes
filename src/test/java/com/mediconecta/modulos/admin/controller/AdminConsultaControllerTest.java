package com.mediconecta.modulos.admin.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.mediconecta.modulos.admin.service.BusquedaFichaService;
import com.mediconecta.modulos.admin.service.DatosAdminService;
import com.mediconecta.modulos.admin.service.SistemaService;
import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;

/**
 * Como el controlador traduce los parametros del pedido antes de llamar al service. MockMvc
 * "standalone": solo este controlador con sus services mockeados, sin Spring Security ni base
 * (los permisos se prueban en AdminSeguridadTest).
 */
@ExtendWith(MockitoExtension.class)
class AdminConsultaControllerTest {

	@Mock
	private DatosAdminService datosService;
	@Mock
	private BusquedaFichaService busquedaService;
	@Mock
	private SistemaService sistemaService;

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders
				.standaloneSetup(new AdminConsultaController(datosService, busquedaService, sistemaService))
				.build();
	}

	@Test
	void unDiaDesdeHastaCubreEseDiaEnteroEnHoraArgentina() throws Exception {
		mockMvc.perform(get("/api/admin/datos/viajes").param("desde", "2026-11-14").param("hasta", "2026-11-14"))
				.andExpect(status().isOk());

		// 00:00 de Buenos Aires (UTC-3) del 14 hasta las 00:00 del 15, excluido.
		verify(datosService).viajes(null, null, null, Instant.parse("2026-11-14T03:00:00Z"),
				Instant.parse("2026-11-15T03:00:00Z"), 0, 25);
	}

	@Test
	void sinFechasNoSeFiltraPorFechaYSeUsanLaPaginaYElTamanoPorDefecto() throws Exception {
		mockMvc.perform(get("/api/admin/datos/viajes")).andExpect(status().isOk());

		verify(datosService).viajes(null, null, null, null, null, 0, 25);
	}

	@Test
	void losFiltrosDeViajesLleganTalCual() throws Exception {
		mockMvc.perform(get("/api/admin/datos/viajes").param("enCurso", "false").param("excedio", "true")
				.param("q", "PB-001").param("pagina", "2").param("tamano", "10"))
				.andExpect(status().isOk());

		verify(datosService).viajes(false, true, "PB-001", null, null, 2, 10);
	}

	@Test
	void unaFechaMalEscritaEs400YNoLlegaAlService() throws Exception {
		mockMvc.perform(get("/api/admin/datos/viajes").param("desde", "14/11/2026")).andExpect(status().isBadRequest());

		verifyNoInteractions(datosService);
	}

	@Test
	void lasSuscripcionesSeFiltranPorEstado() throws Exception {
		mockMvc.perform(get("/api/admin/datos/suscripciones").param("estado", "ACTIVA").param("q", "ana"))
				.andExpect(status().isOk());

		verify(datosService).suscripciones(EstadoSuscripcion.ACTIVA, "ana", 0, 25);
	}

	@Test
	void elBuscadorExigeElParametroQ() throws Exception {
		mockMvc.perform(get("/api/admin/buscar")).andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/admin/buscar").param("q", "juana")).andExpect(status().isOk());

		verify(busquedaService).buscar("juana");
	}

	@Test
	void lasFichasYElEstadoDelSistemaDelegan() throws Exception {
		mockMvc.perform(get("/api/admin/fichas/usuarios/10")).andExpect(status().isOk());
		mockMvc.perform(get("/api/admin/fichas/bicicletas/3")).andExpect(status().isOk());
		mockMvc.perform(get("/api/admin/sistema")).andExpect(status().isOk());

		verify(busquedaService).fichaUsuario(10L);
		verify(busquedaService).fichaBicicleta(3L);
		verify(sistemaService).estado();
	}
}

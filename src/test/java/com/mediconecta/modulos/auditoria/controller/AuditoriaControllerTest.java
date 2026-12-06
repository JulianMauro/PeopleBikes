package com.mediconecta.modulos.auditoria.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.mediconecta.modulos.auditoria.entity.RegistroAuditoria;
import com.mediconecta.modulos.auditoria.repository.RegistroAuditoriaRepository;

/**
 * GET /api/admin/auditoria de punta a punta: quien la puede ver y que los filtros (una consulta
 * JPQL con parametros opcionales) hagan lo que dicen contra una base de verdad.
 *
 * Base H2 propia ("auditoria"). Cada test es una transaccion que se revierte: MockMvc corre en el
 * mismo hilo, asi que el pedido ve los registros que el test acaba de guardar.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:auditoria;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Transactional
class AuditoriaControllerTest {

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private RegistroAuditoriaRepository repository;

	private RegistroAuditoria plan;
	private RegistroAuditoria viaje;
	private RegistroAuditoria vencimiento;
	private String tokenAdmin;

	@BeforeEach
	void cargar() throws Exception {
		// Todos los detalles llevan "lote-x" para poder traer solo los de este test.
		plan = guardar(new RegistroAuditoria(5L, "zorro.auditor@ejemplo.com", "EDITAR_PLAN", "PLAN", 501L,
				"lote-x: precio del plan Mensual", "Inflacion de Noviembre"), "2026-11-01T10:00:00Z");
		viaje = guardar(new RegistroAuditoria(6L, "otro.admin@ejemplo.com", "CERRAR_VIAJE", "VIAJE", 502L,
				"lote-x: viaje #502 cerrado a mano", null), "2026-11-02T10:00:00Z");
		vencimiento = guardar(new RegistroAuditoria(null, null, "VENCER_SUSCRIPCION", "SUSCRIPCION", 503L,
				"lote-x: suscripcion vencida", null), "2026-11-03T10:00:00Z");
		repository.flush();
		tokenAdmin = login();
	}

	@Test
	void sinTokenEs401YUnClienteRecibe403() throws Exception {
		mockMvc.perform(get("/api/admin/auditoria")).andExpect(status().isUnauthorized());

		String cuerpo = mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"nombre":"Test","apellido":"Auditoria","email":"cliente-auditoria@ejemplo.com","password":"password123"}
						"""))
				.andExpect(status().is2xxSuccessful())
				.andReturn().getResponse().getContentAsString();
		String token = JsonPath.read(cuerpo, "$.accessToken");

		mockMvc.perform(get("/api/admin/auditoria").header("Authorization", "Bearer " + token))
				.andExpect(status().isForbidden());
	}

	@Test
	void sinFiltrosTraeTodoDelMasNuevoAlMasViejo() throws Exception {
		buscar("q=lote-x")
				.andExpect(jsonPath("$.content[*].entidadId", Matchers.contains(503, 502, 501)));
	}

	@Test
	void filtraPorEntidadAccionYId() throws Exception {
		buscar("q=lote-x&entidad=VIAJE").andExpect(jsonPath("$.content[*].entidadId", Matchers.contains(502)));
		buscar("q=lote-x&accion=EDITAR_PLAN").andExpect(jsonPath("$.content[*].entidadId", Matchers.contains(501)));
		buscar("q=lote-x&entidadId=503").andExpect(jsonPath("$.content[*].accion", Matchers.contains("VENCER_SUSCRIPCION")));
		buscar("q=lote-x&entidad=VIAJE&accion=EDITAR_PLAN").andExpect(jsonPath("$.content", Matchers.empty()));
	}

	@Test
	void elTextoBuscaEnDetalleMotivoYEmailSinImportarMayusculas() throws Exception {
		buscar("q=CERRADO A MANO").andExpect(jsonPath("$.content[*].entidadId", Matchers.contains(502)));
		buscar("q=noviembre").andExpect(jsonPath("$.content[*].entidadId", Matchers.contains(501)));
		buscar("q=ZORRO.AUDITOR").andExpect(jsonPath("$.content[*].entidadId", Matchers.contains(501)));
	}

	@Test
	void losFiltrosEnBlancoNoFiltran() throws Exception {
		// Lo que manda un formulario con los campos sin completar: "" o espacios, no null.
		mockMvc.perform(get("/api/admin/auditoria").param("q", "lote-x").param("entidad", "").param("accion", "   ")
				.header("Authorization", "Bearer " + tokenAdmin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[*].entidadId", Matchers.contains(503, 502, 501)));
	}

	@Test
	void devuelveLosDatosDeCadaRegistroYRespetaElTamanoDePagina() throws Exception {
		buscar("q=lote-x&tamano=1")
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].entidadId").value(503));
		buscar("q=zorro")
				.andExpect(jsonPath("$.content[0].id").value(plan.getId()))
				.andExpect(jsonPath("$.content[0].adminEmail").value("zorro.auditor@ejemplo.com"))
				.andExpect(jsonPath("$.content[0].entidad").value("PLAN"))
				.andExpect(jsonPath("$.content[0].motivo").value("Inflacion de Noviembre"))
				.andExpect(jsonPath("$.content[0].fecha").value("2026-11-01T10:00:00Z"));
	}

	private ResultActions buscar(String parametros) throws Exception {
		return mockMvc.perform(get("/api/admin/auditoria?" + parametros).header("Authorization", "Bearer " + tokenAdmin))
				.andExpect(status().isOk());
	}

	private String login() throws Exception {
		String cuerpo = mockMvc.perform(post("/api/auth/login")
				.header("X-Forwarded-For", "203.0.113.131")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"admin@mediconecta.com\",\"password\":\"admin1234\"}"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(cuerpo, "$.accessToken");
	}

	private RegistroAuditoria guardar(RegistroAuditoria registro, String fecha) {
		ReflectionTestUtils.setField(registro, "fecha", Instant.parse(fecha));
		return repository.save(registro);
	}
}

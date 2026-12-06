package com.mediconecta.modulos.monitoreo.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.mediconecta.modulos.monitoreo.entity.RegistroUsuariosActivos;
import com.mediconecta.modulos.monitoreo.repository.RegistroUsuariosActivosRepository;

/**
 * El valor en vivo lo ve cualquier usuario logueado; el historial, solo un ADMIN. Ademas, que el
 * historial salga de la base del mas reciente al mas viejo (lo ordena la consulta del repositorio).
 *
 * Base H2 propia ("monitoreo"); cada test se revierte al terminar.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:monitoreo;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Transactional
class UsuariosActivosControllerTest {

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private RegistroUsuariosActivosRepository repository;

	@Test
	void sinTokenNoSeVeNiElValorNiElHistorial() throws Exception {
		mockMvc.perform(get("/api/monitoreo/usuarios-activos")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/monitoreo/usuarios-activos/historial")).andExpect(status().isUnauthorized());
	}

	@Test
	void unClienteVeElValorEnVivoPeroNoElHistorial() throws Exception {
		String token = registrarCliente();

		mockMvc.perform(get("/api/monitoreo/usuarios-activos").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.cantidad").isNumber())
				.andExpect(jsonPath("$.timestamp").exists());
		mockMvc.perform(get("/api/monitoreo/usuarios-activos/historial").header("Authorization", "Bearer " + token))
				.andExpect(status().isForbidden());
	}

	@Test
	void unAdminVeElHistorialDelMasRecienteAlMasViejo() throws Exception {
		repository.save(new RegistroUsuariosActivos(4, Instant.parse("2026-11-20T13:00:00Z")));
		repository.save(new RegistroUsuariosActivos(9, Instant.parse("2026-11-20T15:00:00Z")));
		repository.save(new RegistroUsuariosActivos(7, Instant.parse("2026-11-20T14:00:00Z")));
		repository.flush();

		mockMvc.perform(get("/api/monitoreo/usuarios-activos/historial").header("Authorization", "Bearer " + loginAdmin()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].cantidad").value(9))
				.andExpect(jsonPath("$[1].cantidad").value(7))
				.andExpect(jsonPath("$[2].cantidad").value(4))
				.andExpect(jsonPath("$[0].timestamp").value("2026-11-20T15:00:00Z"));
	}

	private String registrarCliente() throws Exception {
		String cuerpo = mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"nombre":"Test","apellido":"Monitoreo","email":"cliente-monitoreo@ejemplo.com","password":"password123"}
						"""))
				.andExpect(status().is2xxSuccessful())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(cuerpo, "$.accessToken");
	}

	private String loginAdmin() throws Exception {
		String cuerpo = mockMvc.perform(post("/api/auth/login")
				.header("X-Forwarded-For", "203.0.113.141")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"admin@mediconecta.com\",\"password\":\"admin1234\"}"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(cuerpo, "$.accessToken");
	}
}

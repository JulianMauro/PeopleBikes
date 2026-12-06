package com.mediconecta.modulos.admin.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.mediconecta.modulos.auditoria.entity.RegistroAuditoria;
import com.mediconecta.modulos.auditoria.repository.RegistroAuditoriaRepository;
import com.mediconecta.modulos.usuario.entity.BloqueoCuenta;
import com.mediconecta.modulos.usuario.repository.BloqueoCuentaRepository;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;

/**
 * Quien entra a cada parte del panel: las consultas (/api/admin/...) las ve un AUDITOR, las
 * acciones directas (/api/admin/acciones/...) solo un ADMIN, y un CLIENTE ninguna. Tambien una
 * accion de punta a punta: HTTP, validacion del motivo, service, base y registro de auditoria.
 *
 * Base H2 propia ("admin"): la del perfil h2 la comparten todos los @SpringBootTest.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:admin;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class AdminSeguridadTest {

	private static final List<String> CONSULTAS = List.of("/api/admin/buscar?q=ab", "/api/admin/datos/viajes",
			"/api/admin/datos/suscripciones", "/api/admin/fichas/usuarios/1", "/api/admin/fichas/bicicletas/1");

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private UsuarioRepository usuarioRepository;
	@Autowired
	private BloqueoCuentaRepository bloqueoRepository;
	@Autowired
	private RegistroAuditoriaRepository auditoriaRepository;

	// No es @Transactional (queremos el flujo real, con commit): los emails llevan un sufijo unico
	// para que el test se pueda correr de nuevo sobre la misma base (PIT lo repite por cada mutante).
	private final String unico = UUID.randomUUID().toString().substring(0, 8);

	@Test
	void sinTokenNoSeEntraAlPanel() throws Exception {
		for (String url : CONSULTAS) {
			mockMvc.perform(get(url)).andExpect(status().isUnauthorized());
		}
		mockMvc.perform(accion("/api/admin/acciones/usuarios/1/desbloquear", "motivo")).andExpect(status().isUnauthorized());
	}

	@Test
	void unClienteRecibe403EnLasConsultasYEnLasAcciones() throws Exception {
		String token = registrar("cliente." + unico + "@ejemplo.com").token();

		for (String url : CONSULTAS) {
			mockMvc.perform(get(url).header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
		}
		mockMvc.perform(accion("/api/admin/acciones/usuarios/1/desbloquear", "motivo")
				.header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
	}

	@Test
	void unAuditorConsultaPeroNoPuedeHacerAcciones() throws Exception {
		String admin = loginAdmin("203.0.113.121");
		mockMvc.perform(post("/api/usuarios")
				.header("Authorization", "Bearer " + admin)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"nombre":"Aldo","apellido":"Auditor","email":"auditor.%s@ejemplo.com","password":"ClaveSegura12345","rol":"AUDITOR"}
						""".formatted(unico)))
				.andExpect(status().isCreated());
		String auditor = login("auditor." + unico + "@ejemplo.com", "ClaveSegura12345", "203.0.113.122");

		mockMvc.perform(get("/api/admin/buscar?q=ab").header("Authorization", "Bearer " + auditor))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.q").value("ab"));
		mockMvc.perform(get("/api/admin/datos/viajes").header("Authorization", "Bearer " + auditor))
				.andExpect(status().isOk());
		for (String url : List.of("/api/admin/acciones/usuarios/1/desbloquear", "/api/admin/acciones/strikes/1/anular",
				"/api/admin/acciones/anclajes/1/fuera-de-servicio")) {
			mockMvc.perform(accion(url, "motivo").header("Authorization", "Bearer " + auditor))
					.andExpect(status().isForbidden());
		}
	}

	@Test
	void unaAccionSinMotivoEs400() throws Exception {
		String admin = loginAdmin("203.0.113.123");

		mockMvc.perform(accion("/api/admin/acciones/usuarios/1/desbloquear", "   ").header("Authorization", "Bearer " + admin))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail", Matchers.containsString("el motivo es obligatorio")));
		mockMvc.perform(accion("/api/admin/acciones/usuarios/1/desbloquear", "x".repeat(301))
				.header("Authorization", "Bearer " + admin))
				.andExpect(status().isBadRequest());
	}

	@Test
	void desbloquearUnaCuentaQueNoEstaBloqueadaEs409() throws Exception {
		Long id = registrar("sin.bloqueo." + unico + "@ejemplo.com").id();
		String admin = loginAdmin("203.0.113.124");

		mockMvc.perform(accion("/api/admin/acciones/usuarios/" + id + "/desbloquear", "motivo")
				.header("Authorization", "Bearer " + admin))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail", Matchers.containsString("no esta bloqueada")));
	}

	@Test
	void unAdminDesbloqueaUnaCuentaYQuedaAuditadoConSuEmailYElMotivo() throws Exception {
		String email = "bloqueada." + unico + "@ejemplo.com";
		Long id = registrar(email).id();
		bloqueoRepository.save(new BloqueoCuenta(usuarioRepository.findById(id).orElseThrow(), "acumulo 3 strikes activos"));
		String admin = loginAdmin("203.0.113.125");

		mockMvc.perform(accion("/api/admin/acciones/usuarios/" + id + "/desbloquear", "pago todo en efectivo")
				.header("Authorization", "Bearer " + admin))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.resultado").value("Cuenta de " + email + " desbloqueada"));

		assertThat(bloqueoRepository.findByUsuarioIdAndActivoTrue(id)).isEmpty();
		List<RegistroAuditoria> registros = auditoriaRepository
				.buscar("USUARIO", "DESBLOQUEAR_CUENTA", id, null, PageRequest.of(0, 5)).getContent();
		assertThat(registros).hasSize(1);
		// El adminId sale del token (@AuthenticationPrincipal), no del cuerpo del pedido.
		assertThat(registros.get(0).getAdminEmail()).isEqualTo("admin@mediconecta.com");
		assertThat(registros.get(0).getMotivo()).isEqualTo("pago todo en efectivo");
	}

	@Test
	void laFichaDeUnUsuarioInexistenteEs404() throws Exception {
		String admin = loginAdmin("203.0.113.126");

		mockMvc.perform(get("/api/admin/fichas/usuarios/999999").header("Authorization", "Bearer " + admin))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("usuario no encontrado"));
	}

	// ------------------------------------------------------------------ helpers

	private record Registrado(Long id, String token) {
	}

	private Registrado registrar(String email) throws Exception {
		String cuerpo = mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"nombre":"Test","apellido":"Panel","email":"%s","password":"password123"}
						""".formatted(email)))
				.andExpect(status().is2xxSuccessful())
				.andReturn().getResponse().getContentAsString();
		return new Registrado(((Number) JsonPath.read(cuerpo, "$.usuario.id")).longValue(), JsonPath.read(cuerpo, "$.accessToken"));
	}

	private String loginAdmin(String ip) throws Exception {
		return login("admin@mediconecta.com", "admin1234", ip);
	}

	private String login(String email, String password, String ip) throws Exception {
		String cuerpo = mockMvc.perform(post("/api/auth/login")
				.header("X-Forwarded-For", ip)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(cuerpo, "$.accessToken");
	}

	private static MockHttpServletRequestBuilder accion(String url, String motivo) {
		return post(url).contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"%s\"}".formatted(motivo));
	}
}

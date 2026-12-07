package com.mediconecta.modulos.reportes;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

/**
 * Seguridad de /api/reportes y, de paso, que las consultas JPQL del inicio son validas contra
 * una base real: con la base vacia tienen que devolver ceros, no errores.
 *
 * Usa una base H2 propia ("reportes"): la del perfil h2 la comparten todos los @SpringBootTest
 * y otros tests crean tickets, asi que "base vacia" dependia del orden de ejecucion (defecto D-10).
 */
@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:reportes;DB_CLOSE_DELAY=-1",
		"app.superadmin-inicial.email=super-reportes@ejemplo.com",
		"app.superadmin-inicial.password=SuperClaveSegura2026" })
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@ExtendWith(OutputCaptureExtension.class)
class ReporteControllerTest {

	@Autowired
	private MockMvc mockMvc;

	private String login(String email, String password, String ip) throws Exception {
		String cuerpo = mockMvc.perform(post("/api/auth/login")
				.header("X-Forwarded-For", ip)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(cuerpo, "$.accessToken");
	}

	@Test
	void sinTokenNoHayResumen() throws Exception {
		mockMvc.perform(get("/api/reportes/resumen")).andExpect(status().isUnauthorized());
	}

	@Test
	void unClienteRecibe403() throws Exception {
		mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"nombre":"Test","apellido":"Reportes","email":"cliente-reportes@ejemplo.com","password":"password123"}
						"""))
				.andExpect(status().is2xxSuccessful());
		String token = login("cliente-reportes@ejemplo.com", "password123", "203.0.113.81");

		mockMvc.perform(get("/api/reportes/resumen").header("Authorization", "Bearer " + token))
				.andExpect(status().isForbidden());
	}

	@Test
	void unAdminVeElResumenConLaBaseVacia() throws Exception {
		String token = login("admin@mediconecta.com", "admin1234", "203.0.113.82");

		mockMvc.perform(get("/api/reportes/resumen").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.zona").value("America/Argentina/Buenos_Aires"))
				.andExpect(jsonPath("$.ahora.viajesEnCurso").value(0))
				.andExpect(jsonPath("$.ahora.bicicletas.DISPONIBLE").value(0))
				.andExpect(jsonPath("$.ahora.docks.LIBRE").value(0))
				.andExpect(jsonPath("$.ahora.ticketsEsperando.cantidad").value(0))
				.andExpect(jsonPath("$.ahora.pagosPendientes.cantidad").value(0))
				.andExpect(jsonPath("$.hoyVsAyer.viajes.nuevo").value(false))
				.andExpect(jsonPath("$.alertas").isArray())
				.andExpect(jsonPath("$.usuariosEnViaje24h").isArray());
	}

	private static final String RANGO = "desde=2026-10-15&hasta=2026-11-14";

	@Test
	void cadaAreaResponde200ConLaBaseVaciaYUnClienteRecibe403() throws Exception {
		String token = login("admin@mediconecta.com", "admin1234", "203.0.113.84");
		for (String area : new String[] { "operacion", "comercial", "soporte", "flota", "usuarios" }) {
			mockMvc.perform(get("/api/reportes/" + area + "?" + RANGO + "&comparar=true")
					.header("Authorization", "Bearer " + token))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.rango.desde").value("2026-10-15"))
					.andExpect(jsonPath("$.rango.comparado").value(true))
					.andExpect(jsonPath("$.indicadores").isMap())
					.andExpect(jsonPath("$.series").isMap());
		}
	}

	@Test
	void unRangoInvalidoEsUn400ConMensaje() throws Exception {
		String token = login("admin@mediconecta.com", "admin1234", "203.0.113.85");
		mockMvc.perform(get("/api/reportes/operacion?desde=2026-11-14&hasta=2026-11-01")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").exists());
		mockMvc.perform(get("/api/reportes/comercial?desde=2020-01-01&hasta=2026-11-01")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/reportes/soporte").header("Authorization", "Bearer " + token))
				.andExpect(status().isBadRequest());
	}

	@Test
	void elCsvSale_conBomYPuntoYComa_yConLaTablaPedida() throws Exception {
		String token = login("admin@mediconecta.com", "admin1234", "203.0.113.86");
		byte[] cuerpo = mockMvc.perform(get("/api/reportes/operacion/csv?" + RANGO + "&tabla=series.viajesPorPeriodo")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
						.string("Content-Disposition", org.hamcrest.Matchers.containsString("reporte-operacion-series.viajesPorPeriodo-2026-10-15_2026-11-14.csv")))
				.andReturn().getResponse().getContentAsByteArray();
		String texto = new String(cuerpo, java.nio.charset.StandardCharsets.UTF_8);
		org.assertj.core.api.Assertions.assertThat(texto).startsWith("\uFEFFperiodo;valor\r\n2026-10-15;0\r\n");

		mockMvc.perform(get("/api/reportes/soporte/csv?" + RANGO + "&tabla=series.tickets")
				.header("Authorization", "Bearer " + token)).andExpect(status().isOk());
		mockMvc.perform(get("/api/reportes/soporte/csv?" + RANGO + "&tabla=rankings.noExiste")
				.header("Authorization", "Bearer " + token)).andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/reportes/inventada/csv?" + RANGO + "&tabla=indicadores")
				.header("Authorization", "Bearer " + token)).andExpect(status().isNotFound());
	}

	/**
	 * Cada exportacion queda en el log (Ley 25.326), y la tabla que viene en la URL no puede
	 * partir la linea: con un salto de linea se podria inventar otra entrada del log.
	 */
	@Test
	void laExportacionQuedaEnElLog_yUnSaltoDeLineaEnLaTablaNoInventaOtraLinea(CapturedOutput salida) throws Exception {
		String token = login("admin@mediconecta.com", "admin1234", "203.0.113.89");
		mockMvc.perform(get("/api/reportes/operacion/csv?" + RANGO + "&tabla=indicadores")
				.header("Authorization", "Bearer " + token)).andExpect(status().isOk());
		org.assertj.core.api.Assertions.assertThat(salida.getOut())
				.contains("exportacion CSV: usuarioId=")
				.contains("area=operacion tabla=indicadores rango=2026-10-15..2026-11-14");

		mockMvc.perform(get("/api/reportes/operacion/csv")
				.param("desde", "2026-10-15").param("hasta", "2026-11-14")
				.param("tabla", "indicadores\r\nINFO exportacion falsa")
				.header("Authorization", "Bearer " + token)).andExpect(status().isBadRequest());
		org.assertj.core.api.Assertions.assertThat(salida.getOut()).doesNotContain("\nINFO exportacion falsa");
	}

	@Test
	void unClienteNoExportaCsv() throws Exception {
		mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"nombre":"Test","apellido":"Csv","email":"cliente-csv@ejemplo.com","password":"password123"}
						"""))
				.andExpect(status().is2xxSuccessful());
		String token = login("cliente-csv@ejemplo.com", "password123", "203.0.113.87");
		mockMvc.perform(get("/api/reportes/operacion/csv?" + RANGO + "&tabla=indicadores")
				.header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
	}

	@Test
	void unaCuentaMarcadaComoPruebaQuedaAfueraDeLosReportesSalvoQueSePidaIncluirla() throws Exception {
		mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"nombre":"Test","apellido":"Prueba","email":"cliente-prueba@ejemplo.com","password":"password123"}
						"""))
				.andExpect(status().is2xxSuccessful());
		String token = login("admin@mediconecta.com", "admin1234", "203.0.113.88");
		String hoy = java.time.LocalDate.now().toString();
		String rango = "desde=" + hoy + "&hasta=" + hoy;

		int antes = registros(token, rango, false);
		String lista = mockMvc.perform(get("/api/usuarios").header("Authorization", "Bearer " + token))
				.andReturn().getResponse().getContentAsString();
		Integer id = ((java.util.List<Integer>) JsonPath.read(lista, "$[?(@.email == 'cliente-prueba@ejemplo.com')].id")).get(0);

		mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/usuarios/" + id + "/prueba")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"esPrueba\":true}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.esPrueba").value(true));

		org.assertj.core.api.Assertions.assertThat(registros(token, rango, false)).isEqualTo(antes - 1);
		org.assertj.core.api.Assertions.assertThat(registros(token, rango, true)).isEqualTo(antes);
	}

	private int registros(String token, String rango, boolean incluirPrueba) throws Exception {
		String cuerpo = mockMvc.perform(get("/api/reportes/usuarios?" + rango + "&incluirPrueba=" + incluirPrueba)
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(cuerpo, "$.indicadores.registros.valor")).intValue();
	}

	@Test
	void unSuperadminTambienVeElResumen() throws Exception {
		String token = login("super-reportes@ejemplo.com", "SuperClaveSegura2026", "203.0.113.83");

		mockMvc.perform(get("/api/reportes/resumen").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk());
	}
}

package com.mediconecta.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.apache.tomcat.util.http.InvalidParameterException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

/**
 * Un pedido que el servidor no puede leer es un error del cliente: 400 en Problem Details, no 500.
 *
 * Lo encontro el escaneo activo de ZAP (defecto D-25): un multipart roto a /api/migraciones y
 * "GET /api/tickets?=" respondian 500 "error interno". MockMvc no arma el multipart ni parsea la
 * URL como Tomcat, asi que el controller de prueba lanza las mismas excepciones que Tomcat y
 * Spring lanzaron en la app levantada (copiadas del log del backend).
 */
class PedidoMalArmadoTest {

	private MockMvc mvc;

	@RestController
	static class Lanzador {

		@GetMapping("/multipart-roto")
		void multipartRoto() {
			throw new MultipartException("Failed to parse multipart servlet request");
		}

		@GetMapping("/parametro-invalido")
		void parametroInvalido() {
			throw new InvalidParameterException(
					"Invalid chunk starting at byte [0] and ending at byte [1] with a value of [=] ignored");
		}

		@GetMapping("/archivo-grande")
		void archivoGrande() {
			throw new MaxUploadSizeExceededException(1024);
		}
	}

	@BeforeEach
	void armar() {
		mvc = MockMvcBuilders.standaloneSetup(new Lanzador()).setControllerAdvice(new GlobalExceptionHandler()).build();
	}

	@Test
	void unMultipartRotoDa400() throws Exception {
		mvc.perform(get("/multipart-roto"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.type").value("about:blank"))
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.detail").value("el pedido esta mal armado y no se pudo leer"));
	}

	@Test
	void unParametroInvalidoEnLaUrlDa400() throws Exception {
		mvc.perform(get("/parametro-invalido"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("el pedido esta mal armado y no se pudo leer"));
	}

	@Test
	void unArchivoDemasiadoGrandeSigueDando413() throws Exception {
		// MaxUploadSizeExceededException hereda de MultipartException: tiene que seguir saliendo 413.
		mvc.perform(get("/archivo-grande")).andExpect(status().isPayloadTooLarge());
	}
}

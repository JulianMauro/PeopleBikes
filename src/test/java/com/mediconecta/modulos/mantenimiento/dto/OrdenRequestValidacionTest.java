package com.mediconecta.modulos.mantenimiento.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.mediconecta.modulos.mantenimiento.entity.TipoOrden;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/** Validaciones de los pedidos de abrir y cerrar una orden de reparacion (Bean Validation, sin Spring). */
class OrdenRequestValidacionTest {

	private static ValidatorFactory factory;
	private static Validator validator;

	@BeforeAll
	static void crearValidador() {
		factory = Validation.buildDefaultValidatorFactory();
		validator = factory.getValidator();
	}

	@AfterAll
	static void cerrarValidador() {
		factory.close();
	}

	// ---------------------------------------------------------------- abrir

	@Test
	void abrirSinAlmacenEsValidoPorqueLaBiciPuedeEstarEnUnoYa() {
		assertThat(errores(new AbrirOrdenRequest(11L, null, TipoOrden.CORRECTIVO, "freno roto"))).isEmpty();
	}

	@Test
	void abrirExigeBicicletaTipoYMotivo() {
		assertThat(errores(new AbrirOrdenRequest(null, 9L, null, " "))).containsExactlyInAnyOrder(
				"la bicicleta es obligatoria", "el tipo es obligatorio", "el motivo es obligatorio");
	}

	@Test
	void elMotivoAdmiteHasta300Caracteres() {
		assertThat(errores(new AbrirOrdenRequest(11L, 9L, TipoOrden.PREVENTIVO, "m".repeat(300)))).isEmpty();
		assertThat(errores(new AbrirOrdenRequest(11L, 9L, TipoOrden.PREVENTIVO, "m".repeat(301))))
				.containsExactly("el motivo no puede superar los 300 caracteres");
	}

	// ---------------------------------------------------------------- cerrar

	/** El costo es opcional y puede ser cero (garantia), pero nunca negativo. */
	@ParameterizedTest
	@NullSource
	@ValueSource(strings = { "0", "0.00", "1500.50" })
	void cerrarAceptaCostoVacioCeroOPositivo(String costo) {
		BigDecimal monto = costo == null ? null : new BigDecimal(costo);

		assertThat(errores(new CerrarOrdenRequest("cambio de camara", monto))).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "-0.01", "-100" })
	void cerrarRechazaUnCostoNegativo(String costo) {
		assertThat(errores(new CerrarOrdenRequest("cambio de camara", new BigDecimal(costo))))
				.containsExactly("el costo no puede ser negativo");
	}

	@Test
	void cerrarExigeContarQueSeHizo() {
		assertThat(errores(new CerrarOrdenRequest("", BigDecimal.ONE))).containsExactly("contá qué se hizo");
	}

	private static List<String> errores(Object request) {
		return validator.validate(request).stream().map(ConstraintViolation::getMessage).toList();
	}
}

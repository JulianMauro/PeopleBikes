package com.mediconecta.modulos.logistica.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.NullSource;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/**
 * Un traslado sin bicis se rechaza antes de llegar al service. Que origen y destino sean
 * "exactamente uno" no es una anotacion: lo valida MovimientoBicisService (ver su test).
 */
class MovimientoBicisRequestValidacionTest {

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

	@Test
	void unTrasladoConUnaBiciEsValido() {
		assertThat(errores(new MovimientoBicisRequest(1L, null, null, 9L, List.of(11L)))).isEmpty();
	}

	@ParameterizedTest
	@NullSource
	@EmptySource
	void unTrasladoSinBicisNoEsValido(List<Long> bicicletaIds) {
		assertThat(errores(new MovimientoBicisRequest(1L, null, null, 9L, bicicletaIds)))
				.containsExactly("el movimiento debe incluir al menos una bicicleta");
	}

	private static List<String> errores(MovimientoBicisRequest request) {
		return validator.validate(request).stream().map(ConstraintViolation::getMessage).toList();
	}
}

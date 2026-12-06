package com.mediconecta.modulos.almacen.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/**
 * Las reglas del alta/edicion de almacen que se validan antes de llegar al service (el
 * controller usa @Valid). Se prueban con el Validator de Bean Validation, sin Spring.
 */
class AlmacenRequestValidacionTest {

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
	void unPedidoCompletoConUnLugarEsValido() {
		assertThat(errores(new AlmacenRequest("Deposito", "Calle 1", 1))).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, -1, -50 })
	void laCapacidadTieneQueSerMayorACero(int capacidad) {
		assertThat(errores(new AlmacenRequest("Deposito", "Calle 1", capacidad)))
				.containsExactly("la capacidad debe ser mayor a 0");
	}

	@Test
	void nombreYDireccionSonObligatorios() {
		assertThat(errores(new AlmacenRequest("  ", "", 10)))
				.containsExactlyInAnyOrder("el nombre es obligatorio", "la direccion es obligatoria");
	}

	@Test
	void elNombreAdmiteHasta100Caracteres() {
		assertThat(errores(new AlmacenRequest("a".repeat(100), "Calle 1", 10))).isEmpty();
		assertThat(errores(new AlmacenRequest("a".repeat(101), "Calle 1", 10)))
				.containsExactly("el nombre no puede superar los 100 caracteres");
	}

	private static List<String> errores(AlmacenRequest request) {
		return validator.validate(request).stream().map(ConstraintViolation::getMessage).toList();
	}
}

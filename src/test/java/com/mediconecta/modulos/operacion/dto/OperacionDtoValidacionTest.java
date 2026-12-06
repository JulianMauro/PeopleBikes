package com.mediconecta.modulos.operacion.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.mediconecta.modulos.operacion.dto.OperacionDto.AlmacenDestinoRequest;
import com.mediconecta.modulos.operacion.dto.OperacionDto.AplicarRebalanceoRequest;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/** Validaciones de los pedidos del tablero de operacion (aplicar rebalanceo y mandar una bici al almacen). */
class OperacionDtoValidacionTest {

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
	void aplicarRebalanceoCompletoEsValido() {
		assertThat(errores(new AplicarRebalanceoRequest(1L, 2L, List.of(100L)))).isEmpty();
	}

	@Test
	void aplicarRebalanceoExigeOrigenDestinoYAlMenosUnaBici() {
		assertThat(errores(new AplicarRebalanceoRequest(null, null, List.of()))).containsExactlyInAnyOrder(
				"la estacion de origen es obligatoria", "la estacion de destino es obligatoria",
				"elegí al menos una bicicleta");
	}

	@Test
	void mandarUnaBiciAlAlmacenExigeElAlmacen() {
		assertThat(errores(new AlmacenDestinoRequest(null))).containsExactly("elegí el almacen");
		assertThat(errores(new AlmacenDestinoRequest(9L))).isEmpty();
	}

	private static List<String> errores(Object request) {
		return validator.validate(request).stream().map(ConstraintViolation::getMessage).toList();
	}
}

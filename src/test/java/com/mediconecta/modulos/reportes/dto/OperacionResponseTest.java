package com.mediconecta.modulos.reportes.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** El mapa de calor es un array: el record tiene que compararlo por contenido, no por referencia (java:S6218). */
class OperacionResponseTest {

	private static OperacionResponse conMapa(int[][] mapa) {
		return new OperacionResponse(null, Map.of(), Map.of(), Map.of("estaciones", List.of()), mapa);
	}

	@Test
	void dosReportesConElMismoMapaDeCalorSonIguales() {
		OperacionResponse a = conMapa(new int[][] { { 1, 2 }, { 3, 4 } });
		OperacionResponse b = conMapa(new int[][] { { 1, 2 }, { 3, 4 } });

		assertThat(a).isEqualTo(b).hasSameHashCodeAs(b);
		assertThat(a.toString()).contains("mapaCalor=[[1, 2], [3, 4]]");
	}

	@Test
	void unaCeldaDistintaLosHaceDistintos() {
		assertThat(conMapa(new int[][] { { 1, 2 } })).isNotEqualTo(conMapa(new int[][] { { 1, 3 } }));
	}
}

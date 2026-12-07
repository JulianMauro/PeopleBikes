package com.mediconecta.modulos.reportes.dto;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Reporte de operacion: cuanto y como se usan las bicis. Las series traen todos los baldes del
 * rango (con 0 donde no hubo viajes). {@code mapaCalor[dia][hora]}: dia 0 = lunes.
 */
public record OperacionResponse(
		RangoDto rango,
		Map<String, Indicador> indicadores,
		Map<String, List<PuntoSerie>> series,
		Map<String, List<FilaRanking>> rankings,
		int[][] mapaCalor) implements ReporteTabular {

	/*
	 * Un record compara sus campos con equals(), y en un array eso compara la referencia, no el
	 * contenido: dos reportes iguales darian distintos. Se compara el mapa de calor celda por celda.
	 */
	@Override
	public boolean equals(Object otro) {
		return otro instanceof OperacionResponse o
				&& Objects.equals(rango, o.rango)
				&& Objects.equals(indicadores, o.indicadores)
				&& Objects.equals(series, o.series)
				&& Objects.equals(rankings, o.rankings)
				&& Arrays.deepEquals(mapaCalor, o.mapaCalor);
	}

	@Override
	public int hashCode() {
		return Objects.hash(rango, indicadores, series, rankings, Arrays.deepHashCode(mapaCalor));
	}

	@Override
	public String toString() {
		return "OperacionResponse[rango=" + rango + ", indicadores=" + indicadores + ", series=" + series
				+ ", rankings=" + rankings + ", mapaCalor=" + Arrays.deepToString(mapaCalor) + "]";
	}
}

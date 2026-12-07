package com.mediconecta.modulos.reportes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.reportes.dto.FilaRanking;
import com.mediconecta.modulos.reportes.dto.PuntoSerie;
import com.mediconecta.modulos.reportes.dto.ReporteResponse;
import com.mediconecta.modulos.reportes.dto.ViajeFila;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.BiciFila;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.Conteo;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.MovimientoFila;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.TicketFila;
import com.mediconecta.modulos.reportes.repository.ReporteRepository;
import com.mediconecta.modulos.reportes.repository.ReporteRepository.OcupacionEstacion;
import com.mediconecta.modulos.tickets.entity.CategoriaTicket;
import com.mediconecta.modulos.tickets.entity.EstadoTicket;

/**
 * Las reglas de negocio del reporte de flota (bicis paradas, uso, fallas, ocupacion), que hasta
 * ahora solo se probaban con la base vacia. Los repositorios son mocks: se prueba la cuenta, no las consultas.
 */
class ReporteFlotaTest {

	private static final ZoneId BA = ZoneId.of("America/Argentina/Buenos_Aires");
	/** Sabado 14/11/2026 a las 12:00 en Buenos Aires. */
	private static final Instant AHORA = Instant.parse("2026-11-14T15:00:00Z");

	private static Instant hace(Duration d) {
		return AHORA.minus(d);
	}

	private static BigDecimal valor(ReporteResponse r, String indicador) {
		return r.indicadores().get(indicador).valor();
	}

	private final ReporteRepository repo = mock(ReporteRepository.class);
	private final ReporteNegocioRepository negocio = mock(ReporteNegocioRepository.class);
	private final ReporteFlotaService service = new ReporteFlotaService(repo, negocio);
	private final RangoFechas rango = RangoFechas.de("2026-11-01", "2026-11-14", "DIA", BA, 366);

	private ViajeFila viaje(long bicicletaId) {
		return new ViajeFila(1L, Instant.parse("2026-11-05T12:00:00Z"), Instant.parse("2026-11-05T12:20:00Z"),
				false, false, 1L, "Plaza", 2L, "Centro", 1L, "Pase diario", bicicletaId, 10L);
	}

	private TicketFila ticket(CategoriaTicket categoria, Long biciId, String codigo, String creado) {
		return new TicketFila(1L, categoria, EstadoTicket.ABIERTO, Instant.parse(creado), null, null, null, null,
				biciId, codigo);
	}

	@BeforeEach
	void datos() {
		when(negocio.bicicletasConUltimoViaje()).thenReturn(List.of(
				new BiciFila(1L, "PB-1", "DISPONIBLE", false, hace(Duration.ofDays(20))),
				new BiciFila(2L, "PB-2", "DISPONIBLE", false, hace(Duration.ofDays(2))),
				new BiciFila(3L, "PB-3", "DESACTIVADA", false, null),
				new BiciFila(4L, "PB-4", "EN_REPARACION", true, null),
				new BiciFila(5L, "PB-5", "DISPONIBLE", false, null),
				new BiciFila(6L, "PB-6", "DISPONIBLE", false, hace(Duration.ofDays(14))),
				new BiciFila(7L, "PB-7", "DISPONIBLE", false, hace(Duration.ofDays(14).plusMinutes(1)))));
		when(repo.viajesEntre(any(), any(), anyBoolean()))
				.thenReturn(List.of(viaje(2), viaje(2), viaje(2), viaje(1), viaje(1), viaje(6)));
		when(negocio.movimientosEntre(any(), any())).thenReturn(List.of(
				new MovimientoFila(Instant.parse("2026-11-02T15:00:00Z"), 3),
				new MovimientoFila(Instant.parse("2026-11-02T18:00:00Z"), 2),
				new MovimientoFila(Instant.parse("2026-11-05T12:00:00Z"), 1)));
		when(negocio.ticketsDelRango(any(), any(), anyBoolean())).thenReturn(List.of(
				ticket(CategoriaTicket.BICICLETA, 1L, "PB-1", "2026-11-03T12:00:00Z"),
				ticket(CategoriaTicket.BICICLETA, 1L, "PB-1", "2026-11-04T12:00:00Z"),
				// justo al empezar el rango (00:00 del 1/11 en Buenos Aires): cuenta
				ticket(CategoriaTicket.BICICLETA, 2L, "PB-2", "2026-11-01T03:00:00Z"),
				ticket(CategoriaTicket.BICICLETA, null, null, "2026-11-04T12:00:00Z"),
				ticket(CategoriaTicket.ANCLAJE, 2L, "PB-2", "2026-11-04T12:00:00Z"),
				// creado antes del rango (el repositorio trae tambien los tocados en el rango)
				ticket(CategoriaTicket.BICICLETA, 2L, "PB-2", "2026-11-01T02:59:59Z")));
		when(repo.ocupacionPorEstacion()).thenReturn(List.of(
				new OcupacionEstacion(10L, "Plaza", 3, 1, 0),
				new OcupacionEstacion(11L, "Centro", 0, 0, 0),
				new OcupacionEstacion(12L, "Parque", 1, 1, 2),
				new OcupacionEstacion(13L, "Sur", 1, 2, 0)));
		when(negocio.accionesFueraServicio(any(), any())).thenReturn(4L);
		when(negocio.stockPorAlmacen()).thenReturn(List.of(new Conteo(1L, "Deposito", 5)));
		Map<EstadoBicicleta, Long> porEstado = new EnumMap<>(EstadoBicicleta.class);
		porEstado.put(EstadoBicicleta.DISPONIBLE, 5L);
		porEstado.put(EstadoBicicleta.DESACTIVADA, 1L);
		when(repo.bicicletasPorEstado()).thenReturn(porEstado);
	}

	private ReporteResponse reporte() {
		return Armado.armar(rango, false, r -> service.calcular(r, AHORA, false));
	}

	/**
	 * Parada = fuera de un almacen, no DESACTIVADA, y sin viajar hace MAS de 14 dias (o nunca).
	 * PB-1 (20 dias), PB-5 (nunca) y PB-7 (14 dias y 1 minuto) estan paradas; PB-6 (14 dias justos) todavia no.
	 */
	@Test
	void unaBiciEstaParadaSiNoViajaHaceMasDe14Dias() {
		ReporteResponse r = reporte();

		assertThat(valor(r, "bicicletasParadas")).isEqualByComparingTo("3");
		// la que nunca viajo (sin dias) va primero; despues de mas a menos dias
		assertThat(r.rankings().get("biciParadas"))
				.extracting(FilaRanking::id, FilaRanking::etiqueta, FilaRanking::valor)
				.containsExactly(
						tuple(5L, "PB-5 (DISPONIBLE)", null),
						tuple(1L, "PB-1 (DISPONIBLE)", new BigDecimal("20")),
						tuple(7L, "PB-7 (DISPONIBLE)", new BigDecimal("14")));
	}

	@Test
	void cuentaElUsoDeCadaBiciYLasQueNoSalieron() {
		ReporteResponse r = reporte();

		assertThat(valor(r, "bicicletas")).isEqualByComparingTo("7");
		assertThat(valor(r, "bicicletasConViajes")).isEqualByComparingTo("3");
		assertThat(valor(r, "bicicletasSinViajes")).isEqualByComparingTo("4");
		assertThat(r.rankings().get("usoPorBici"))
				.extracting(FilaRanking::etiqueta, FilaRanking::valor)
				.containsExactly(tuple("PB-2", new BigDecimal("3")), tuple("PB-1", new BigDecimal("2")),
						tuple("PB-6", new BigDecimal("1")));
		assertThat(r.rankings().get("biciSinViajes")).extracting(FilaRanking::etiqueta)
				.containsExactly("PB-3 (DESACTIVADA)", "PB-4 (EN_REPARACION)", "PB-5 (DISPONIBLE)", "PB-7 (DISPONIBLE)");
	}

	/** Solo cuentan los tickets de categoria BICICLETA, con bici, creados dentro del rango. */
	@Test
	void lasFallasSonTicketsDeBicicletaCreadosEnElRango() {
		ReporteResponse r = reporte();

		assertThat(valor(r, "fallasReportadas")).isEqualByComparingTo("3");
		assertThat(r.rankings().get("fallasPorBici"))
				.extracting(FilaRanking::etiqueta, FilaRanking::valor)
				.containsExactly(tuple("PB-1", new BigDecimal("2")), tuple("PB-2", new BigDecimal("1")));
	}

	@Test
	void losMovimientosSeCuentanYSeSumanPorDia() {
		ReporteResponse r = reporte();

		assertThat(valor(r, "movimientos")).isEqualByComparingTo("3");
		assertThat(valor(r, "bicisMovidas")).isEqualByComparingTo("6");
		List<PuntoSerie> porDia = r.series().get("bicisMovidas");
		assertThat(porDia).hasSize(14);
		assertThat(porDia.get(1)).isEqualTo(new PuntoSerie("2026-11-02", new BigDecimal("5")));
		assertThat(r.series().get("movimientos").get(1).valor()).isEqualByComparingTo("2");
		assertThat(r.series().get("movimientos").get(4).valor()).isEqualByComparingTo("1");
	}

	/** Ocupacion = ocupados / (ocupados + libres + fuera de servicio), redondeada; una estacion sin docks da 0. */
	@Test
	void laOcupacionYLosDocksRotosSeCalculanPorEstacion() {
		ReporteResponse r = reporte();

		assertThat(r.rankings().get("ocupacionPorEstacion"))
				.extracting(FilaRanking::etiqueta, FilaRanking::valor)
				.containsExactly(tuple("Plaza", new BigDecimal("75")), tuple("Centro", new BigDecimal("0")),
						tuple("Parque", new BigDecimal("25")), tuple("Sur", new BigDecimal("33")));
		assertThat(valor(r, "docksFueraServicio")).isEqualByComparingTo("2");
		assertThat(valor(r, "docksMarcadosFueraServicio")).isEqualByComparingTo("4");
		assertThat(r.rankings().get("docksFueraServicioPorEstacion"))
				.extracting(FilaRanking::id, FilaRanking::valor)
				.containsExactly(tuple(12L, new BigDecimal("2")));
		assertThat(r.rankings().get("stockPorAlmacen")).extracting(FilaRanking::etiqueta).containsExactly("Deposito");
		assertThat(r.rankings().get("bicisPorEstado")).extracting(FilaRanking::etiqueta)
				.containsExactly("DISPONIBLE", "DESACTIVADA");
	}

	@Test
	void elRankingDeUsoMuestraSoloLasDiezMasUsadas() {
		List<ViajeFila> viajes = new ArrayList<>();
		// la bici i hace i viajes: la 12 es la mas usada
		LongStream.rangeClosed(1, 12).forEach(i -> LongStream.range(0, i).forEach(v -> viajes.add(viaje(i))));
		when(repo.viajesEntre(any(), any(), anyBoolean())).thenReturn(viajes);

		List<FilaRanking> uso = reporte().rankings().get("usoPorBici");

		assertThat(uso).hasSize(10);
		assertThat(uso.get(0).id()).isEqualTo(12L);
		assertThat(uso.get(9).id()).isEqualTo(3L);
	}

	/** Bicis, paradas y docks rotos son una foto de hoy: no tiene sentido compararlos con el periodo anterior. */
	@Test
	void loQueEsUnaFotoDeHoyNoSeComparaConElPeriodoAnterior() {
		ReporteResponse r = service.flota(rango, true, false);

		assertThat(r.indicadores().get("bicicletas").anterior()).isNull();
		assertThat(r.indicadores().get("bicicletasParadas").anterior()).isNull();
		assertThat(r.indicadores().get("docksFueraServicio").anterior()).isNull();
		assertThat(r.indicadores().get("movimientos").anterior()).isEqualByComparingTo("3");
		assertThat(r.indicadores().get("movimientos").variacion()).isZero();
	}
}

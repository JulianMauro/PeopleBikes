package com.mediconecta.modulos.reportes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.mediconecta.modulos.estacion.entity.EstadoDock;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.reportes.dto.Alerta;
import com.mediconecta.modulos.reportes.dto.Alerta.Gravedad;
import com.mediconecta.modulos.reportes.dto.FilaRanking;
import com.mediconecta.modulos.reportes.dto.PuntoSerie;
import com.mediconecta.modulos.reportes.dto.ReporteResponse;
import com.mediconecta.modulos.reportes.dto.ResumenResponse;
import com.mediconecta.modulos.reportes.dto.ViajeFila;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.BiciFila;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.Conteo;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.MovimientoFila;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.TicketFila;
import com.mediconecta.modulos.reportes.repository.ReporteRepository;
import com.mediconecta.modulos.reportes.repository.ReporteRepository.ConteoConMasViejo;
import com.mediconecta.modulos.reportes.repository.ReporteRepository.OcupacionEstacion;
import com.mediconecta.modulos.reportes.repository.ReporteRepository.PagosPendientes;
import com.mediconecta.modulos.tickets.entity.CategoriaTicket;
import com.mediconecta.modulos.tickets.entity.EstadoTicket;

/**
 * Las reglas de negocio de dos reportes que hasta ahora solo se probaban con la base vacia:
 * el de flota (bicis paradas, uso, fallas, ocupacion) y las alertas de la pantalla de inicio.
 * Los repositorios son mocks: se prueba la cuenta, no las consultas.
 */
class ReporteFlotaYAlertasTest {

	private static final ZoneId BA = ZoneId.of("America/Argentina/Buenos_Aires");
	/** Sabado 14/11/2026 a las 12:00 en Buenos Aires. */
	private static final Instant AHORA = Instant.parse("2026-11-14T15:00:00Z");

	private static Instant hace(Duration d) {
		return AHORA.minus(d);
	}

	private static BigDecimal valor(ReporteResponse r, String indicador) {
		return r.indicadores().get(indicador).valor();
	}

	@Nested
	class Flota {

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

	@Nested
	class Resumen {

		private final ReporteRepository repo = mock(ReporteRepository.class);
		/** Umbrales por defecto: viaje abierto 3 h, ticket sin tomar 15 min, pago pendiente 24 h, por vencer 3 dias. */
		private final ResumenService service = new ResumenService(repo, new ReportesConfig(BA.getId(), 366, 3, 15, 24, 3));

		private final ConteoConMasViejo nada = new ConteoConMasViejo(0, null);

		@BeforeEach
		void baseSinNovedades() {
			when(repo.bicicletasPorEstado()).thenReturn(Map.of());
			when(repo.docksPorEstado()).thenReturn(Map.of());
			when(repo.ticketsAbiertos()).thenReturn(nada);
			when(repo.pagosPendientes()).thenReturn(new PagosPendientes(0, BigDecimal.ZERO, null));
			when(repo.recaudacion(any(), any(), any())).thenReturn(BigDecimal.ZERO);
			when(repo.viajesAbiertosAntesDe(any())).thenReturn(nada);
			when(repo.ticketsAbiertosAntesDe(any())).thenReturn(nada);
			when(repo.pagosPendientesAntesDe(any())).thenReturn(nada);
			when(repo.ocupacionPorEstacion()).thenReturn(List.of());
			when(repo.usuariosEnViajeDesde(any())).thenReturn(List.of());
		}

		private List<Alerta> alertas() {
			return service.resumen(AHORA).alertas();
		}

		private Alerta unica() {
			List<Alerta> alertas = alertas();
			assertThat(alertas).hasSize(1);
			return alertas.get(0);
		}

		@Test
		void sinNovedadesNoHayAlertas() {
			assertThat(alertas()).isEmpty();
		}

		/** El endpoint usa la hora real; el resto de los tests fija AHORA para no depender del reloj. */
		@Test
		void elResumenPublicoSeArmaConLaHoraActual() {
			ResumenResponse resumen = service.resumen();

			assertThat(resumen.generadoEn()).isCloseTo(Instant.now(), within(5, ChronoUnit.SECONDS));
			assertThat(resumen.alertas()).isEmpty();
		}

		@Test
		void cadaAlertaMiraDesdeSuUmbral() {
			alertas();

			verify(repo).viajesAbiertosAntesDe(hace(Duration.ofHours(3)));
			verify(repo).ticketsAbiertosAntesDe(hace(Duration.ofMinutes(15)));
			verify(repo).pagosPendientesAntesDe(hace(Duration.ofHours(24)));
			verify(repo).suscripcionesPorVencer(AHORA, AHORA.plus(Duration.ofDays(3)));
		}

		@Test
		void unViajeAbiertoHaceMuchoEsUnaAlertaAlta() {
			when(repo.viajesAbiertosAntesDe(any())).thenReturn(new ConteoConMasViejo(1, hace(Duration.ofMinutes(200))));

			Alerta alerta = unica();

			assertThat(alerta.tipo()).isEqualTo("VIAJE_ABIERTO");
			assertThat(alerta.gravedad()).isEqualTo(Gravedad.ALTA);
			assertThat(alerta.titulo()).isEqualTo("1 viaje abierto hace mucho");
			assertThat(alerta.detalle()).startsWith("El mas viejo empezo hace 3 h 20 min (umbral: 3 h).");
			assertThat(alerta.ruta()).isEqualTo("/tickets");
		}

		/** Como se escribe la espera del mas viejo: minutos, horas y minutos, o dias desde las 48 h. */
		@ParameterizedTest(name = "{0} minutos -> \"{1}\"")
		@CsvSource({ "0, 0 min", "59, 59 min", "60, 1 h 0 min", "61, 1 h 1 min", "2879, 47 h 59 min", "2880, 2 dias",
				"4400, 3 dias", "-30, 0 min" })
		void laEsperaSeEscribeEnUnidadesLegibles(long minutos, String texto) {
			when(repo.ticketsAbiertosAntesDe(any()))
					.thenReturn(new ConteoConMasViejo(2, hace(Duration.ofMinutes(minutos))));

			Alerta alerta = unica();

			assertThat(alerta.tipo()).isEqualTo("TICKET_SIN_TOMAR");
			assertThat(alerta.titulo()).isEqualTo("2 tickets sin tomar");
			assertThat(alerta.detalle()).isEqualTo("El mas viejo espera hace " + texto + " (umbral: 15 min).");
		}

		@Test
		void sinFechaDelMasViejoLaEsperaQuedaComoSignoDePregunta() {
			when(repo.pagosPendientesAntesDe(any())).thenReturn(new ConteoConMasViejo(1, null));

			Alerta alerta = unica();

			assertThat(alerta.titulo()).isEqualTo("1 pago pendiente viejo");
			assertThat(alerta.detalle()).isEqualTo("El mas viejo se creo hace ? (umbral: 24 h).");
			assertThat(alerta.ruta()).isNull();
		}

		@ParameterizedTest(name = "{0} inconsistentes -> \"{1}\"")
		@CsvSource({ "1, 1 bicicleta inconsistente", "3, 3 bicicletas inconsistentes" })
		void lasBicisInconsistentesSonUnaAlertaAlta(long cantidad, String titulo) {
			when(repo.bicicletasInconsistentes()).thenReturn(cantidad);

			Alerta alerta = unica();

			assertThat(alerta.gravedad()).isEqualTo(Gravedad.ALTA);
			assertThat(alerta.titulo()).isEqualTo(titulo);
		}

		@Test
		void lasSuscripcionesPorVencerSonUnaAlertaBaja() {
			when(repo.suscripcionesPorVencer(any(), any())).thenReturn(1L);

			Alerta alerta = unica();

			assertThat(alerta.gravedad()).isEqualTo(Gravedad.BAJA);
			assertThat(alerta.titulo()).isEqualTo("1 suscripcion por vencer");
			assertThat(alerta.detalle()).isEqualTo("Vencen en los proximos 3 dias.");
		}

		/** Vacia = sin bicis; llena = sin docks libres (si esta vacia no se mira si esta llena). */
		@Test
		void lasEstacionesVaciasLlenasOConDocksRotosGeneranAlertas() {
			when(repo.ocupacionPorEstacion()).thenReturn(List.of(
					new OcupacionEstacion(1L, "Plaza", 0, 6, 0),
					new OcupacionEstacion(2L, "Centro", 6, 0, 0),
					new OcupacionEstacion(3L, "Parque", 0, 0, 2),
					new OcupacionEstacion(4L, "Normal", 3, 3, 0),
					new OcupacionEstacion(5L, "Sur", 2, 2, 1)));

			List<Alerta> alertas = alertas();

			assertThat(alertas).extracting(Alerta::tipo, Alerta::titulo, Alerta::detalle).containsExactly(
					tuple("ESTACION_VACIA", "2 estaciones vacias", "Sin ninguna bici: Plaza, Parque."),
					tuple("ESTACION_LLENA", "1 estacion llena", "Sin un dock libre para devolver: Centro."),
					tuple("DOCKS_FUERA_SERVICIO", "3 docks fuera de servicio", "Por estacion: Parque (2), Sur (1)."));
		}

		@Test
		void conUnaSolaEstacionEnProblemasLosTitulosVanEnSingular() {
			when(repo.ocupacionPorEstacion()).thenReturn(List.of(
					new OcupacionEstacion(1L, "Plaza", 0, 5, 1),
					new OcupacionEstacion(2L, "Centro", 6, 0, 0)));

			assertThat(alertas()).extracting(Alerta::titulo)
					.containsExactly("1 estacion vacia", "1 estacion llena", "1 dock fuera de servicio");
		}

		/** La lista va de mas grave a menos; dentro de una gravedad, en el orden en que se arman. */
		@Test
		void lasAlertasSeOrdenanPorGravedad() {
			when(repo.viajesAbiertosAntesDe(any())).thenReturn(new ConteoConMasViejo(2, hace(Duration.ofHours(5))));
			when(repo.bicicletasInconsistentes()).thenReturn(1L);
			when(repo.ticketsAbiertosAntesDe(any())).thenReturn(new ConteoConMasViejo(1, hace(Duration.ofMinutes(20))));
			when(repo.ocupacionPorEstacion()).thenReturn(List.of(new OcupacionEstacion(1L, "Plaza", 0, 5, 1)));
			when(repo.pagosPendientesAntesDe(any())).thenReturn(new ConteoConMasViejo(3, hace(Duration.ofHours(30))));
			when(repo.suscripcionesPorVencer(any(), any())).thenReturn(4L);

			assertThat(alertas()).extracting(Alerta::tipo, Alerta::gravedad).containsExactly(
					tuple("VIAJE_ABIERTO", Gravedad.ALTA),
					tuple("BICI_INCONSISTENTE", Gravedad.ALTA),
					tuple("TICKET_SIN_TOMAR", Gravedad.MEDIA),
					tuple("ESTACION_VACIA", Gravedad.MEDIA),
					tuple("PAGO_PENDIENTE_VIEJO", Gravedad.MEDIA),
					tuple("DOCKS_FUERA_SERVICIO", Gravedad.BAJA),
					tuple("SUSCRIPCION_POR_VENCER", Gravedad.BAJA));
		}

		@Test
		void elBloqueAhoraMuestraEstadosYPendientesConSuEspera() {
			Map<EstadoBicicleta, Long> bicis = new EnumMap<>(EstadoBicicleta.class);
			bicis.put(EstadoBicicleta.DISPONIBLE, 8L);
			bicis.put(EstadoBicicleta.EN_VIAJE, 2L);
			when(repo.bicicletasPorEstado()).thenReturn(bicis);
			when(repo.docksPorEstado()).thenReturn(Map.of(EstadoDock.LIBRE, 4L));
			when(repo.viajesEnCurso()).thenReturn(2L);
			when(repo.suscripcionesVigentes(AHORA)).thenReturn(9L);
			when(repo.cuentasBloqueadas()).thenReturn(1L);
			when(repo.ticketsAbiertos()).thenReturn(new ConteoConMasViejo(3, hace(Duration.ofMinutes(42))));
			when(repo.pagosPendientes()).thenReturn(new PagosPendientes(2, new BigDecimal("1500"), hace(Duration.ofHours(2))));

			ResumenResponse.Ahora ahora = service.resumen(AHORA).ahora();

			assertThat(ahora.viajesEnCurso()).isEqualTo(2);
			assertThat(ahora.bicicletas()).containsEntry("DISPONIBLE", 8L).containsEntry("EN_VIAJE", 2L);
			assertThat(ahora.docks()).containsEntry("LIBRE", 4L);
			assertThat(ahora.suscripcionesVigentes()).isEqualTo(9);
			assertThat(ahora.cuentasBloqueadas()).isEqualTo(1);
			assertThat(ahora.ticketsEsperando()).isEqualTo(new ResumenResponse.Pendientes(3, 42L));
			assertThat(ahora.pagosPendientes().minutosMasViejo()).isEqualTo(120L);
			assertThat(ahora.pagosPendientes().monto()).isEqualByComparingTo("1500");
		}

		/** Hoy de 00:00 a las 12:00 contra ayer de 00:00 a las 12:00 (hora de Buenos Aires), no contra el dia entero. */
		@Test
		void hoyVsAyerComparaContraLaMismaHoraDeAyer() {
			Instant inicioHoy = Instant.parse("2026-11-14T03:00:00Z");
			Instant inicioAyer = Instant.parse("2026-11-13T03:00:00Z");
			Instant mismaHoraAyer = Instant.parse("2026-11-13T15:00:00Z");
			when(repo.viajesIniciados(inicioHoy, AHORA)).thenReturn(10L);
			when(repo.viajesIniciados(inicioAyer, mismaHoraAyer)).thenReturn(8L);
			when(repo.recaudacion(ConceptoPago.MEMBRESIA, inicioHoy, AHORA)).thenReturn(new BigDecimal("1000"));
			when(repo.recaudacion(ConceptoPago.MEMBRESIA, inicioAyer, mismaHoraAyer)).thenReturn(new BigDecimal("500"));
			when(repo.recaudacion(ConceptoPago.TIEMPO_EXTRA, inicioHoy, AHORA)).thenReturn(new BigDecimal("200"));
			when(repo.usuariosNuevos(inicioHoy, AHORA)).thenReturn(3L);

			ResumenResponse.HoyVsAyer hoy = service.resumen(AHORA).hoyVsAyer();

			assertThat(hoy.viajes().valor()).isEqualByComparingTo("10");
			assertThat(hoy.viajes().anterior()).isEqualByComparingTo("8");
			assertThat(hoy.viajes().variacion()).isEqualTo(0.25);
			assertThat(hoy.recaudacion().valor()).isEqualByComparingTo("1200");
			assertThat(hoy.recaudacion().anterior()).isEqualByComparingTo("500");
			assertThat(hoy.recaudacionMembresias().variacion()).isEqualTo(1.0);
			assertThat(hoy.recaudacionTiempoExtra().nuevo()).isTrue();
			assertThat(hoy.usuariosNuevos().nuevo()).isTrue();
		}

		@Test
		void elGraficoDeLasUltimas24hAgrupaPorHoraLocal() {
			when(repo.usuariosEnViajeDesde(hace(Duration.ofHours(24)))).thenReturn(List.<Object[]>of(
					new Object[] { Instant.parse("2026-11-14T13:00:00Z"), 4L },
					new Object[] { Instant.parse("2026-11-14T14:00:00Z"), 7 }));

			ResumenResponse resumen = service.resumen(AHORA);

			assertThat(resumen.zona()).isEqualTo("America/Argentina/Buenos_Aires");
			assertThat(resumen.usuariosEnViaje24h()).containsExactly(
					new PuntoSerie("2026-11-14T10:00", new BigDecimal("4")),
					new PuntoSerie("2026-11-14T11:00", new BigDecimal("7")));
		}
	}
}

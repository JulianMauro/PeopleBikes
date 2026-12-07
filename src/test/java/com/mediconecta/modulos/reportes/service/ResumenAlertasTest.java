package com.mediconecta.modulos.reportes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.mediconecta.modulos.estacion.entity.EstadoDock;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.reportes.dto.Alerta;
import com.mediconecta.modulos.reportes.dto.Alerta.Gravedad;
import com.mediconecta.modulos.reportes.dto.PuntoSerie;
import com.mediconecta.modulos.reportes.dto.ReporteResponse;
import com.mediconecta.modulos.reportes.dto.ResumenResponse;
import com.mediconecta.modulos.reportes.repository.ReporteRepository;
import com.mediconecta.modulos.reportes.repository.ReporteRepository.ConteoConMasViejo;
import com.mediconecta.modulos.reportes.repository.ReporteRepository.OcupacionEstacion;
import com.mediconecta.modulos.reportes.repository.ReporteRepository.PagosPendientes;

/**
 * Las alertas de la pantalla de inicio del panel, que hasta ahora solo se probaban con la base vacia.
 * El repositorio es un mock: se prueba la cuenta, no las consultas.
 */
class ResumenAlertasTest {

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

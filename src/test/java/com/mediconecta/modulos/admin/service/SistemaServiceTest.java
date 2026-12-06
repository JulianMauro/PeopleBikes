package com.mediconecta.modulos.admin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.management.ManagementFactory;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mediconecta.modulos.admin.dto.AdminDto.SistemaResponse;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.membresia.service.VencimientoSuscripcionService;
import com.mediconecta.modulos.membresia.service.VencimientoSuscripcionService.Resultado;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.entity.ResultadoWebhook;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoService;
import com.mediconecta.modulos.pago.repository.PagoRepository;
import com.mediconecta.modulos.pago.repository.WebhookMercadoPagoRepository;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;
import com.mediconecta.testutil.Datos;

import jakarta.jms.ConnectionFactory;
import jakarta.jms.JMSException;

/**
 * Pantalla de estado del sistema. La base y el broker son mocks: asi se puede simular que
 * estan caidos sin apagar nada, que es justamente lo que esta pantalla tiene que mostrar bien.
 */
@ExtendWith(MockitoExtension.class)
class SistemaServiceTest {

	private static final long MEGA = 1024 * 1024;

	@Mock
	private DataSource dataSource;
	@Mock
	private ConnectionFactory connectionFactory;
	@Mock
	private MercadoPagoService mercadoPagoService;
	@Mock
	private VencimientoSuscripcionService vencimientoService;
	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private BicicletaRepository bicicletaRepository;
	@Mock
	private ViajeRepository viajeRepository;
	@Mock
	private PagoRepository pagoRepository;
	@Mock
	private WebhookMercadoPagoRepository webhookRepository;

	@Mock
	private Connection conexionBase;
	@Mock
	private DatabaseMetaData metaData;
	@Mock
	private jakarta.jms.Connection conexionBroker;

	private SistemaService service;

	@BeforeEach
	void setUp() throws Exception {
		service = new SistemaService(dataSource, connectionFactory, mercadoPagoService, vencimientoService,
				usuarioRepository, bicicletaRepository, viajeRepository, pagoRepository, webhookRepository);
		// Por defecto todo anda; cada test rompe lo que quiere probar.
		lenient().when(dataSource.getConnection()).thenReturn(conexionBase);
		lenient().when(conexionBase.isValid(3)).thenReturn(true);
		lenient().when(conexionBase.getMetaData()).thenReturn(metaData);
		lenient().when(metaData.getDatabaseProductName()).thenReturn("PostgreSQL");
		lenient().when(metaData.getDatabaseProductVersion()).thenReturn("16.2");
		lenient().when(connectionFactory.createConnection()).thenReturn(conexionBroker);
	}

	@Test
	void conTodoAndandoLaBaseYElBrokerDicenOkYSeCierranLasConexiones() throws Exception {
		SistemaResponse estado = service.estado();

		assertThat(estado.baseDeDatos()).containsEntry("ok", true).containsEntry("producto", "PostgreSQL 16.2")
				.containsKey("latenciaMs").doesNotContainKey("error");
		// Con mocks la "latencia" es casi cero: un numero enorme o negativo seria una cuenta mal hecha.
		assertThat((Long) estado.baseDeDatos().get("latenciaMs")).isBetween(0L, 2_000L);
		assertThat(estado.colaMensajes()).containsEntry("ok", true).doesNotContainKey("error");
		assertThat((Long) estado.colaMensajes().get("latenciaMs")).isBetween(0L, 2_000L);
		// try-with-resources: si no se cerraran, cada refresco de la pantalla dejaria una conexion colgada.
		verify(conexionBase).close();
		verify(conexionBroker).close();
	}

	@Test
	void siLaBaseNoRespondeSeMarcaCaidaConElErrorYElRestoSigue() throws Exception {
		when(dataSource.getConnection()).thenThrow(new SQLException("Connection refused"));

		SistemaResponse estado = service.estado();

		assertThat(estado.baseDeDatos()).containsEntry("ok", false).containsEntry("error", "Connection refused")
				.doesNotContainKey("producto");
		assertThat(estado.colaMensajes()).containsEntry("ok", true);
	}

	@Test
	void unaConexionInvalidaSeMarcaComoNoOk() throws Exception {
		when(conexionBase.isValid(3)).thenReturn(false);

		assertThat(service.estado().baseDeDatos()).containsEntry("ok", false);
	}

	@Test
	void siElBrokerEstaCaidoSeMarcaCaidoConElError() throws Exception {
		when(connectionFactory.createConnection()).thenThrow(new JMSException("Could not connect to broker"));

		SistemaResponse estado = service.estado();

		assertThat(estado.colaMensajes()).containsEntry("ok", false).containsEntry("error", "Could not connect to broker")
				.doesNotContainKey("latenciaMs");
		assertThat(estado.baseDeDatos()).containsEntry("ok", true);
	}

	@ParameterizedTest(name = "habilitado={0} -> {1}")
	@CsvSource({ "true, MERCADO_PAGO", "false, SIMULADA" })
	void elModoDeLaPasarelaDependeDeSiMercadoPagoEstaHabilitado(boolean habilitado, String modo) {
		when(mercadoPagoService.habilitado()).thenReturn(habilitado);

		assertThat(service.estado().pasarelaPagos()).containsEntry("modo", modo);
	}

	@Test
	void cuentaLosWebhooksConErrorDeLasUltimas24Horas() {
		when(webhookRepository.countByResultadoAndFechaRecepcionAfter(eq(ResultadoWebhook.ERROR), any(Instant.class)))
				.thenReturn(4L);
		Instant haceUnDia = Instant.now().minus(Duration.ofHours(24));

		SistemaResponse estado = service.estado();

		ArgumentCaptor<Instant> desde = ArgumentCaptor.forClass(Instant.class);
		verify(webhookRepository).countByResultadoAndFechaRecepcionAfter(eq(ResultadoWebhook.ERROR), desde.capture());
		assertThat(desde.getValue()).isBetween(haceUnDia.minusSeconds(5), haceUnDia.plusSeconds(5));
		assertThat(estado.pasarelaPagos()).containsEntry("webhooksConErrorUltimas24h", 4L);
	}

	@Test
	void siElVencimientoNuncaCorrioSoloDiceQueNoSeEjecuto() {
		when(vencimientoService.ultimaEjecucion()).thenReturn(null);

		assertThat(service.estado().vencimientos()).containsExactly(java.util.Map.entry("ejecutada", false));
	}

	@Test
	void siElVencimientoCorrioMuestraCuandoYCuantasVencio() {
		Instant cuando = Instant.parse("2026-11-20T03:00:00Z");
		when(vencimientoService.ultimaEjecucion()).thenReturn(new Resultado(cuando, 3, 2));

		assertThat(service.estado().vencimientos())
				.containsEntry("ejecutada", true)
				.containsEntry("ejecutadaEn", "2026-11-20T03:00:00Z")
				.containsEntry("vencidas", 3)
				.containsEntry("avisosPrevios", 2);
	}

	@Test
	void losContadoresSalenDeLosRepositoriosYSoloCuentanPagosPendientes() {
		Pago pendiente1 = new Pago(Datos.cliente(10L), null, null, ConceptoPago.TIEMPO_EXTRA, BigDecimal.TEN);
		Pago pendiente2 = new Pago(Datos.cliente(10L), null, null, ConceptoPago.TIEMPO_EXTRA, BigDecimal.TEN);
		Pago pagado = new Pago(Datos.cliente(10L), null, null, ConceptoPago.TIEMPO_EXTRA, BigDecimal.TEN);
		pagado.confirmar("MP-1");
		Pago pendiente3 = new Pago(Datos.cliente(10L), null, null, ConceptoPago.MEMBRESIA, BigDecimal.TEN);
		Pago rechazado = new Pago(Datos.cliente(10L), null, null, ConceptoPago.TIEMPO_EXTRA, BigDecimal.TEN);
		rechazado.rechazar();
		when(usuarioRepository.count()).thenReturn(12L);
		when(bicicletaRepository.count()).thenReturn(30L);
		when(viajeRepository.count()).thenReturn(100L);
		when(viajeRepository.countByFechaFinIsNull()).thenReturn(4L);
		when(pagoRepository.findAll()).thenReturn(List.of(pendiente1, pagado, pendiente2, rechazado, pendiente3));

		assertThat(service.estado().contadores())
				.containsEntry("usuarios", 12L)
				.containsEntry("bicicletas", 30L)
				.containsEntry("viajesTotales", 100L)
				.containsEntry("viajesEnCurso", 4L)
				.containsEntry("pagosPendientes", 3L);
	}

	@Test
	void informaHoraZonaJavaYUptimeDeLaJvm() {
		Instant antes = Instant.now();
		long uptimeAntes = ManagementFactory.getRuntimeMXBean().getUptime() / 1000;

		SistemaResponse estado = service.estado();

		assertThat(estado.ahora()).isBetween(antes, Instant.now());
		assertThat(estado.zona()).isEqualTo(ZoneId.systemDefault().getId());
		assertThat(estado.java()).isEqualTo(System.getProperty("java.version"));
		assertThat(estado.uptimeSegundos()).isBetween(uptimeAntes, ManagementFactory.getRuntimeMXBean().getUptime() / 1000);
	}

	@Test
	void laMemoriaSeInformaEnMegasYLaUsadaNoSuperaLaReservada() {
		SistemaResponse estado = service.estado();

		Runtime rt = Runtime.getRuntime();
		long usada = (Long) estado.memoria().get("usadaMb");
		assertThat(usada).isPositive().isLessThanOrEqualTo(rt.totalMemory() / MEGA);
		assertThat(estado.memoria()).containsEntry("maximaMb", rt.maxMemory() / MEGA);
	}
}

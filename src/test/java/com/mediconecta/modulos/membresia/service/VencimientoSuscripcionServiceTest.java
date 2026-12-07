package com.mediconecta.modulos.membresia.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.notificacion.entity.TipoNotificacion;
import com.mediconecta.modulos.notificacion.service.NotificacionService;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.testutil.Datos;

@ExtendWith(MockitoExtension.class)
class VencimientoSuscripcionServiceTest {

	@Mock
	private SuscripcionUsuarioRepository repository;
	@Mock
	private NotificacionService notificacionService;
	@Mock
	private AuditoriaService auditoriaService;

	private VencimientoSuscripcionService service;
	/** El job de cada hora, sobre el mismo service: lo que corre el scheduler. */
	private VencimientoSuscripcionJob job;
	private Usuario cliente;
	private Membresia plan;

	@BeforeEach
	void setUp() {
		service = new VencimientoSuscripcionService(repository, notificacionService, auditoriaService, 3);
		job = new VencimientoSuscripcionJob(service);
		cliente = Datos.cliente(10L);
		plan = Datos.membresia();
	}

	private SuscripcionUsuario suscripcion(long id, Instant inicio, Instant fin) {
		return Datos.conId(new SuscripcionUsuario(cliente, plan, inicio, fin), id);
	}

	@Test
	void unaSuscripcionVencidaPasaAVencidaYAvisaAlUsuario() {
		Instant ahora = Instant.now();
		SuscripcionUsuario vieja = suscripcion(1L, ahora.minus(40, ChronoUnit.DAYS), ahora.minus(1, ChronoUnit.HOURS));
		when(repository.vencidasAl(any())).thenReturn(List.of(vieja));
		when(repository.porVencerSinAviso(any(), any())).thenReturn(List.of());
		when(repository.findByUsuarioId(10L)).thenReturn(List.of(vieja));

		var resultado = service.procesar();

		assertThat(vieja.getEstado()).isEqualTo(EstadoSuscripcion.VENCIDA);
		assertThat(resultado.vencidas()).isEqualTo(1);
		verify(notificacionService).crear(eq(cliente), eq(null), eq(TipoNotificacion.PLAN_VENCIDO), any());
	}

	@Test
	void unPlanPorVencerAvisaUnaSolaVez() {
		Instant ahora = Instant.now();
		SuscripcionUsuario porVencer = suscripcion(2L, ahora.minus(27, ChronoUnit.DAYS), ahora.plus(2, ChronoUnit.DAYS));
		when(repository.vencidasAl(any())).thenReturn(List.of());
		when(repository.porVencerSinAviso(any(), any())).thenReturn(List.of(porVencer));
		when(repository.findByUsuarioId(10L)).thenReturn(List.of(porVencer));

		var resultado = service.procesar();

		assertThat(resultado.avisosPrevios()).isEqualTo(1);
		assertThat(porVencer.isAvisoVencimientoEnviado()).isTrue();
		verify(notificacionService).crear(eq(cliente), eq(null), eq(TipoNotificacion.PLAN_POR_VENCER), any());
	}

	@Test
	void siYaTieneElProximoPlanNoSeAvisaPeroSeMarcaComoAvisado() {
		Instant ahora = Instant.now();
		SuscripcionUsuario actual = suscripcion(3L, ahora.minus(27, ChronoUnit.DAYS), ahora.plus(2, ChronoUnit.DAYS));
		SuscripcionUsuario siguiente = suscripcion(4L, actual.getFechaFin(), actual.getFechaFin().plus(30, ChronoUnit.DAYS));
		when(repository.vencidasAl(any())).thenReturn(List.of());
		when(repository.porVencerSinAviso(any(), any())).thenReturn(List.of(actual));
		when(repository.findByUsuarioId(10L)).thenReturn(List.of(actual, siguiente));

		var resultado = service.procesar();

		assertThat(resultado.avisosPrevios()).isZero();
		verify(notificacionService, never()).crear(any(), any(), eq(TipoNotificacion.PLAN_POR_VENCER), any());
	}

	private String mensajeDe(TipoNotificacion tipo) {
		ArgumentCaptor<String> mensaje = ArgumentCaptor.forClass(String.class);
		verify(notificacionService).crear(eq(cliente), eq(null), eq(tipo), mensaje.capture());
		return mensaje.getValue();
	}

	@Test
	void sinOtroPlanElAvisoDeVencidoInvitaAContratarUnoNuevo() {
		Instant ahora = Instant.now();
		SuscripcionUsuario vieja = suscripcion(1L, ahora.minus(40, ChronoUnit.DAYS), ahora.minus(1, ChronoUnit.HOURS));
		when(repository.vencidasAl(any())).thenReturn(List.of(vieja));
		when(repository.porVencerSinAviso(any(), any())).thenReturn(List.of());
		when(repository.findByUsuarioId(10L)).thenReturn(List.of(vieja));

		service.procesar();

		assertThat(mensajeDe(TipoNotificacion.PLAN_VENCIDO))
				.isEqualTo("Venció tu plan Pase diario. Para seguir sacando bicis, contratá uno desde Planes.");
	}

	@Test
	void siYaArrancoElPlanSiguienteElAvisoDeVencidoLoDice() {
		Instant ahora = Instant.now();
		SuscripcionUsuario vieja = suscripcion(1L, ahora.minus(30, ChronoUnit.DAYS), ahora.minus(1, ChronoUnit.HOURS));
		SuscripcionUsuario nueva = suscripcion(2L, vieja.getFechaFin(), vieja.getFechaFin().plus(30, ChronoUnit.DAYS));
		when(repository.vencidasAl(any())).thenReturn(List.of(vieja));
		when(repository.porVencerSinAviso(any(), any())).thenReturn(List.of());
		when(repository.findByUsuarioId(10L)).thenReturn(List.of(vieja, nueva));

		service.procesar();

		assertThat(mensajeDe(TipoNotificacion.PLAN_VENCIDO)).isEqualTo("Terminó tu plan Pase diario. Ya sigue el próximo.");
		assertThat(nueva.getEstado()).isEqualTo(EstadoSuscripcion.ACTIVA);
	}

	/**
	 * Cuando cuenta "otro plan vigente" para no mandar el aviso previo. La actual vence en 2 dias;
	 * las horas del otro plan son relativas a ese fin.
	 */
	static Stream<Arguments> otrosPlanes() {
		return Stream.of(
				Arguments.of("activo que arranca justo al terminar", EstadoSuscripcion.ACTIVA, 0, 720, false),
				Arguments.of("activo que ya habia arrancado", EstadoSuscripcion.ACTIVA, -100, 720, false),
				Arguments.of("activo que arranca despues del fin", EstadoSuscripcion.ACTIVA, 1, 720, true),
				Arguments.of("cancelado", EstadoSuscripcion.CANCELADA, 0, 720, true),
				Arguments.of("activo pero ya terminado", EstadoSuscripcion.ACTIVA, -200, -49, true),
				Arguments.of("activo sin fecha de fin", EstadoSuscripcion.ACTIVA, 0, null, true));
	}

	@ParameterizedTest(name = "otro plan {0} -> avisa: {4}")
	@MethodSource("otrosPlanes")
	void soloUnPlanActivoYVigenteQueEmpalmaEvitaElAvisoPrevio(String caso, EstadoSuscripcion estado, int inicioHoras,
			Integer finHoras, boolean avisa) {
		Instant ahora = Instant.now();
		SuscripcionUsuario actual = suscripcion(3L, ahora.minus(27, ChronoUnit.DAYS), ahora.plus(2, ChronoUnit.DAYS));
		Instant fin = actual.getFechaFin();
		SuscripcionUsuario otro = suscripcion(4L, fin.plus(inicioHoras, ChronoUnit.HOURS),
				finHoras == null ? null : fin.plus(finHoras, ChronoUnit.HOURS));
		if (estado == EstadoSuscripcion.CANCELADA) {
			otro.cancelar();
		}
		when(repository.vencidasAl(any())).thenReturn(List.of());
		when(repository.porVencerSinAviso(any(), any())).thenReturn(List.of(actual));
		when(repository.findByUsuarioId(10L)).thenReturn(List.of(actual, otro));

		var resultado = service.procesar();

		assertThat(resultado.avisosPrevios()).isEqualTo(avisa ? 1 : 0);
		assertThat(actual.isAvisoVencimientoEnviado()).isTrue();
	}

	/** La propia suscripcion no cuenta como "otro plan". */
	@Test
	void laMismaSuscripcionNoCuentaComoPlanSiguiente() {
		Instant ahora = Instant.now();
		SuscripcionUsuario actual = suscripcion(3L, ahora.minus(27, ChronoUnit.DAYS), ahora.plus(2, ChronoUnit.DAYS));
		when(repository.vencidasAl(any())).thenReturn(List.of());
		when(repository.porVencerSinAviso(any(), any())).thenReturn(List.of(actual));
		when(repository.findByUsuarioId(10L)).thenReturn(List.of(actual));

		assertThat(service.procesar().avisosPrevios()).isEqualTo(1);
	}

	/** Texto del aviso segun cuanto falta. Si la fecha ya paso (no deberia) dice "hoy", nunca dias negativos. */
	@ParameterizedTest(name = "vence en {0} horas -> \"{1}\"")
	@CsvSource({ "5, hoy", "25, en 1 día", "49, en 2 días", "73, en 3 días", "-30, hoy" })
	void elAvisoPrevioDiceCuantoFalta(int horas, String cuando) {
		Instant fin = Instant.now().plus(horas, ChronoUnit.HOURS);
		SuscripcionUsuario porVencer = suscripcion(2L, fin.minus(30, ChronoUnit.DAYS), fin);
		when(repository.vencidasAl(any())).thenReturn(List.of());
		when(repository.porVencerSinAviso(any(), any())).thenReturn(List.of(porVencer));
		when(repository.findByUsuarioId(10L)).thenReturn(List.of(porVencer));

		service.procesar();

		String dia = DateTimeFormatter.ofPattern("dd/MM").format(fin.atZone(ZoneId.of("America/Argentina/Buenos_Aires")));
		assertThat(mensajeDe(TipoNotificacion.PLAN_POR_VENCER)).isEqualTo("Tu plan Pase diario vence " + cuando + " ("
				+ dia + "). Renovalo desde Planes para no quedarte sin bici.");
	}

	@Test
	void buscaLosPlanesPorVencerDentroDeLosDiasDeAvisoConfigurados() {
		when(repository.vencidasAl(any())).thenReturn(List.of());
		when(repository.porVencerSinAviso(any(), any())).thenReturn(List.of());

		var resultado = service.procesar();

		ArgumentCaptor<Instant> desde = ArgumentCaptor.forClass(Instant.class);
		ArgumentCaptor<Instant> hasta = ArgumentCaptor.forClass(Instant.class);
		verify(repository).porVencerSinAviso(desde.capture(), hasta.capture());
		verify(repository).vencidasAl(resultado.ejecutadaEn());
		assertThat(desde.getValue()).isEqualTo(resultado.ejecutadaEn());
		assertThat(Duration.between(desde.getValue(), hasta.getValue())).isEqualTo(Duration.ofDays(3));
	}

	@Test
	void cuentaLasVencidasYLasAuditaComoSistema() {
		Instant ahora = Instant.now();
		SuscripcionUsuario a = suscripcion(1L, ahora.minus(40, ChronoUnit.DAYS), ahora.minus(2, ChronoUnit.DAYS));
		SuscripcionUsuario b = suscripcion(2L, ahora.minus(40, ChronoUnit.DAYS), ahora.minus(1, ChronoUnit.HOURS));
		when(repository.vencidasAl(any())).thenReturn(List.of(a, b));
		when(repository.porVencerSinAviso(any(), any())).thenReturn(List.of());
		when(repository.findByUsuarioId(10L)).thenReturn(List.of(a, b));

		var resultado = service.procesar();

		assertThat(resultado.vencidas()).isEqualTo(2);
		assertThat(a.getEstado()).isEqualTo(EstadoSuscripcion.VENCIDA);
		assertThat(b.getEstado()).isEqualTo(EstadoSuscripcion.VENCIDA);
		verify(auditoriaService).registrarSistema("VENCER_SUSCRIPCIONES", "SUSCRIPCION", null,
				"2 suscripciones pasaron a VENCIDA");
	}

	@Test
	void sinVencidasNoSeAuditaNadaYQuedaRegistradaLaPasada() {
		when(repository.vencidasAl(any())).thenReturn(List.of());
		when(repository.porVencerSinAviso(any(), any())).thenReturn(List.of());
		assertThat(service.ultimaEjecucion()).isNull();

		var resultado = service.procesar();

		assertThat(resultado.vencidas()).isZero();
		assertThat(resultado.avisosPrevios()).isZero();
		assertThat(service.ultimaEjecucion()).isEqualTo(resultado);
		verify(auditoriaService, never()).registrarSistema(any(), any(), any(), any());
	}

	@Test
	void elJobProgramadoHaceUnaPasadaCompleta() {
		Instant ahora = Instant.now();
		SuscripcionUsuario vieja = suscripcion(1L, ahora.minus(40, ChronoUnit.DAYS), ahora.minus(1, ChronoUnit.HOURS));
		when(repository.vencidasAl(any())).thenReturn(List.of(vieja));
		when(repository.porVencerSinAviso(any(), any())).thenReturn(List.of());
		when(repository.findByUsuarioId(10L)).thenReturn(List.of(vieja));

		job.programado();

		assertThat(vieja.getEstado()).isEqualTo(EstadoSuscripcion.VENCIDA);
		assertThat(service.ultimaEjecucion().vencidas()).isEqualTo(1);
	}

	/** Corre cada hora: solo deja una linea en el log si vencio algo o mando algun aviso. */
	@Test
	void elJobProgramadoSoloDejaLogCuandoHizoAlgo() {
		Instant ahora = Instant.now();
		SuscripcionUsuario vieja = suscripcion(1L, ahora.minus(40, ChronoUnit.DAYS), ahora.minus(1, ChronoUnit.HOURS));
		SuscripcionUsuario porVencer = suscripcion(2L, ahora.minus(27, ChronoUnit.DAYS), ahora.plus(2, ChronoUnit.DAYS));
		when(repository.vencidasAl(any())).thenReturn(List.of(), List.of(vieja), List.of());
		when(repository.porVencerSinAviso(any(), any())).thenReturn(List.of(), List.of(), List.of(porVencer));
		when(repository.findByUsuarioId(10L)).thenReturn(List.of(vieja, porVencer));
		Logger logger = (Logger) LoggerFactory.getLogger(VencimientoSuscripcionJob.class);
		ListAppender<ILoggingEvent> log = new ListAppender<>();
		log.start();
		logger.addAppender(log);
		try {
			job.programado(); // nada que hacer
			assertThat(log.list).isEmpty();

			job.programado(); // una vencida
			job.programado(); // un aviso previo
			assertThat(log.list).extracting(ILoggingEvent::getFormattedMessage).containsExactly(
					"vencimientos: 1 suscripciones vencidas, 0 avisos previos",
					"vencimientos: 0 suscripciones vencidas, 1 avisos previos");
		} finally {
			logger.detachAppender(log);
		}
	}

	/** Si la base falla, el job no tira la excepcion al scheduler (la proxima hora se reintenta). */
	@Test
	void unErrorEnElJobProgramadoNoSePropaga() {
		when(repository.vencidasAl(any())).thenThrow(new IllegalStateException("base caida"));

		assertThatCode(() -> job.programado()).doesNotThrowAnyException();
		assertThat(service.ultimaEjecucion()).isNull();
		verify(notificacionService, never()).crear(any(), any(), any(), any());
	}
}

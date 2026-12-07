package com.mediconecta.modulos.membresia.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.membresia.entity.TipoMembresia;
import com.mediconecta.modulos.membresia.repository.MembresiaRepository;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.notificacion.entity.Notificacion;
import com.mediconecta.modulos.notificacion.entity.TipoNotificacion;
import com.mediconecta.modulos.notificacion.repository.NotificacionRepository;
import com.mediconecta.modulos.usuario.entity.Rol;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;

/**
 * D-30: el job que corre cada hora no guardaba nada. Llamaba a procesar() desde la misma clase,
 * asi que el @Transactional no se aplicaba: vencer() y la marca del aviso quedaban en entidades
 * sueltas, y cada hora volvian a salir las mismas notificaciones.
 *
 * Contra una base de verdad y sin transaccion en el test (como el scheduler): con mocks, o con
 * un test @Transactional, el problema no se ve. Se llama dos veces, como dos horas seguidas.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:vencimiento-programado;DB_CLOSE_DELAY=-1")
@ActiveProfiles("h2")
class VencimientoProgramadoTest {

	@Autowired
	private VencimientoSuscripcionJob job;
	@Autowired
	private UsuarioRepository usuarios;
	@Autowired
	private MembresiaRepository membresias;
	@Autowired
	private SuscripcionUsuarioRepository suscripciones;
	@Autowired
	private NotificacionRepository notificaciones;

	@Test
	void elJobGuardaElVencimientoYAvisaUnaSolaVez() {
		Instant ahora = Instant.now();
		Usuario usuario = usuario();
		SuscripcionUsuario vieja = suscripciones.save(new SuscripcionUsuario(usuario, plan(),
				ahora.minus(2, ChronoUnit.DAYS), ahora.minus(1, ChronoUnit.HOURS)));

		job.programado();
		job.programado();

		assertThat(notificaciones.findByUsuarioIdOrderByFechaEnvioDesc(usuario.getId()))
				.extracting(Notificacion::getTipo).containsExactly(TipoNotificacion.PLAN_VENCIDO);
		assertThat(suscripciones.findById(vieja.getId()).orElseThrow().getEstado()).isEqualTo(EstadoSuscripcion.VENCIDA);
	}

	@Test
	void elJobGuardaQueYaAvisoQueElPlanEstaPorVencer() {
		Instant ahora = Instant.now();
		Usuario usuario = usuario();
		SuscripcionUsuario porVencer = suscripciones.save(new SuscripcionUsuario(usuario, plan(),
				ahora.minus(5, ChronoUnit.DAYS), ahora.plus(2, ChronoUnit.DAYS)));

		job.programado();
		job.programado();

		assertThat(notificaciones.findByUsuarioIdOrderByFechaEnvioDesc(usuario.getId()))
				.extracting(Notificacion::getTipo).containsExactly(TipoNotificacion.PLAN_POR_VENCER);
		assertThat(suscripciones.findById(porVencer.getId()).orElseThrow().isAvisoVencimientoEnviado()).isTrue();
	}

	private Usuario usuario() {
		String unico = UUID.randomUUID().toString().substring(0, 8);
		return usuarios.save(new Usuario("Prueba", "Vencimiento", unico + "@ejemplo.com", "hash", unico, "111", Rol.CLIENTE));
	}

	private Membresia plan() {
		return membresias.save(new Membresia("Plan " + UUID.randomUUID().toString().substring(0, 6), TipoMembresia.SEMANAL,
				30, new BigDecimal("1000"), new BigDecimal("10"), 5, 0));
	}
}

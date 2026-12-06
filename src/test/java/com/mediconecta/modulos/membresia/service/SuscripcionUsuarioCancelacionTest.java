package com.mediconecta.modulos.membresia.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.cupon.service.CuponService;
import com.mediconecta.modulos.membresia.dto.SuscripcionResponse;
import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.membresia.repository.MembresiaRepository;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.pago.service.PagoService;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.testutil.Datos;

/** Lo que el cliente hace con sus suscripciones ya contratadas: verlas y cancelarlas (solo las propias). */
@ExtendWith(MockitoExtension.class)
class SuscripcionUsuarioCancelacionTest {

	@Mock
	private SuscripcionUsuarioRepository suscripcionUsuarioRepository;
	@Mock
	private MembresiaRepository membresiaRepository;
	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private PagoService pagoService;
	@Mock
	private CuponService cuponService;

	private SuscripcionUsuarioService service;
	private Usuario duena;
	private Membresia plan;

	@BeforeEach
	void setUp() {
		service = new SuscripcionUsuarioService(suscripcionUsuarioRepository, membresiaRepository, usuarioRepository,
				pagoService, cuponService);
		duena = Datos.cliente(10L);
		plan = Datos.membresia();
	}

	private SuscripcionUsuario suscripcion(long id) {
		return Datos.conId(new SuscripcionUsuario(duena, plan, Instant.now(), Instant.now().plus(1, ChronoUnit.DAYS)), id);
	}

	@Test
	void elClienteCancelaSuPropiaSuscripcion() {
		SuscripcionUsuario propia = suscripcion(3L);
		when(suscripcionUsuarioRepository.findById(3L)).thenReturn(Optional.of(propia));

		service.cancelar(10L, 3L);

		assertThat(propia.getEstado()).isEqualTo(EstadoSuscripcion.CANCELADA);
	}

	@Test
	void nadieCancelaLaSuscripcionDeOtroUsuario() {
		SuscripcionUsuario ajena = suscripcion(3L);
		when(suscripcionUsuarioRepository.findById(3L)).thenReturn(Optional.of(ajena));

		assertThatThrownBy(() -> service.cancelar(77L, 3L))
				.isInstanceOf(ResponseStatusException.class)
				.hasMessageContaining("de otro usuario")
				.satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
		assertThat(ajena.getEstado()).isEqualTo(EstadoSuscripcion.ACTIVA);
	}

	@Test
	void cancelarUnaSuscripcionInexistenteDa404() {
		when(suscripcionUsuarioRepository.findById(3L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.cancelar(10L, 3L))
				.isInstanceOf(ResponseStatusException.class)
				.hasMessageContaining("suscripcion no encontrada")
				.satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	@Test
	void listarPropiasDevuelveLasDelUsuarioConSuPlan() {
		SuscripcionUsuario vieja = suscripcion(1L);
		vieja.vencer();
		SuscripcionUsuario actual = suscripcion(2L);
		when(suscripcionUsuarioRepository.findByUsuarioId(10L)).thenReturn(List.of(vieja, actual));

		List<SuscripcionResponse> propias = service.listarPropias(10L);

		assertThat(propias).extracting(SuscripcionResponse::id).containsExactly(1L, 2L);
		assertThat(propias).extracting(SuscripcionResponse::estado)
				.containsExactly(EstadoSuscripcion.VENCIDA, EstadoSuscripcion.ACTIVA);
		assertThat(propias).allSatisfy(s -> {
			assertThat(s.usuarioId()).isEqualTo(10L);
			assertThat(s.membresiaId()).isEqualTo(1L);
		});
	}

	/** El usuario sale del token: si no esta en la base es un error interno, no un 404 para el cliente. */
	@Test
	void contratarConUnUsuarioQueNoExisteEsUnErrorInterno() {
		when(usuarioRepository.findByIdParaActualizar(10L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.contratar(10L, 1L))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("usuario autenticado no encontrado");
		verify(membresiaRepository, never()).findById(any());
	}
}

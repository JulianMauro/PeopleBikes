package com.mediconecta.modulos.usuario.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.usuario.dto.BloqueoCuentaResponse;
import com.mediconecta.modulos.usuario.entity.BloqueoCuenta;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.BloqueoCuentaRepository;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.testutil.Datos;

/** Bloqueo de cuenta por strikes: consultarlo y que un admin lo levante. */
@ExtendWith(MockitoExtension.class)
class BloqueoCuentaServiceTest {

	@Mock
	private BloqueoCuentaRepository bloqueoCuentaRepository;
	@Mock
	private UsuarioRepository usuarioRepository;

	private BloqueoCuentaService service;
	private Usuario cliente;
	private BloqueoCuenta bloqueo;

	@BeforeEach
	void setUp() {
		service = new BloqueoCuentaService(bloqueoCuentaRepository, usuarioRepository);
		cliente = Datos.cliente(10L);
		bloqueo = Datos.conId(new BloqueoCuenta(cliente, "3 strikes activos"), 4L);
	}

	private void conBloqueoActivo() {
		when(bloqueoCuentaRepository.findByUsuarioIdAndActivoTrue(10L)).thenReturn(Optional.of(bloqueo));
	}

	private void sinBloqueo() {
		when(bloqueoCuentaRepository.findByUsuarioIdAndActivoTrue(10L)).thenReturn(Optional.empty());
	}

	private static void assert404(org.assertj.core.api.ThrowableAssert.ThrowingCallable accion) {
		assertThatThrownBy(accion)
				.isInstanceOf(ResponseStatusException.class)
				.hasMessageContaining("no tiene un bloqueo activo")
				.satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	@Test
	void estaBloqueadoSoloSiTieneUnBloqueoActivo() {
		conBloqueoActivo();
		assertThat(service.estaBloqueado(10L)).isTrue();
	}

	@Test
	void sinBloqueoActivoNoEstaBloqueado() {
		sinBloqueo();
		assertThat(service.estaBloqueado(10L)).isFalse();
	}

	@Test
	void obtenerActivoDevuelveElMotivo() {
		conBloqueoActivo();

		BloqueoCuentaResponse activo = service.obtenerActivo(10L);

		assertThat(activo.id()).isEqualTo(4L);
		assertThat(activo.usuarioId()).isEqualTo(10L);
		assertThat(activo.motivo()).isEqualTo("3 strikes activos");
		assertThat(activo.activo()).isTrue();
		assertThat(activo.fechaBloqueo()).isNotNull();
		assertThat(activo.fechaDesbloqueo()).isNull();
	}

	@Test
	void obtenerActivoSinBloqueoDa404() {
		sinBloqueo();
		assert404(() -> service.obtenerActivo(10L));
	}

	@Test
	void unAdminLevantaElBloqueoYQuedaRegistradoQuienYCuando() {
		conBloqueoActivo();
		Usuario admin = Datos.admin(99L);
		when(usuarioRepository.findById(99L)).thenReturn(Optional.of(admin));

		BloqueoCuentaResponse levantado = service.desbloquear(10L, 99L);

		assertThat(levantado.activo()).isFalse();
		assertThat(levantado.fechaDesbloqueo()).isNotNull();
		assertThat(bloqueo.isActivo()).isFalse();
		assertThat(bloqueo.getAdminDesbloqueo()).isSameAs(admin);
	}

	@Test
	void desbloquearSinBloqueoActivoDa404() {
		sinBloqueo();
		assert404(() -> service.desbloquear(10L, 99L));
	}

	/** El admin sale del token: si no esta en la base es un error interno y el bloqueo sigue. */
	@Test
	void conUnAdminInexistenteElBloqueoSigueActivo() {
		conBloqueoActivo();
		when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.desbloquear(10L, 99L))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("usuario autenticado no encontrado");
		assertThat(bloqueo.isActivo()).isTrue();
		assertThat(bloqueo.getFechaDesbloqueo()).isNull();
	}
}

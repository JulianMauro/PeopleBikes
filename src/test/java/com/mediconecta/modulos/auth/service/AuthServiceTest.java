package com.mediconecta.modulos.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.auth.dto.AuthResponse;
import com.mediconecta.modulos.auth.dto.LoginRequest;
import com.mediconecta.modulos.auth.dto.RefreshRequest;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.seguridad.jwt.JwtTokenProvider;
import com.mediconecta.testutil.Datos;

/**
 * Login y refresh. El proveedor de tokens es el real (firma, emisor y vencimiento de verdad); solo
 * se simulan el AuthenticationManager (que compara el hash BCrypt) y la base.
 *
 * Reglas: el email se normaliza antes de autenticar; un login fallido da siempre el mismo 401, sin
 * decir si fallo el email, la password o si la cuenta esta bloqueada; el refresh solo acepta un
 * refresh token valido (no un access token, ni uno vencido o firmado con otra clave) de un usuario
 * que existe y esta activo.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

	private static final String SECRETO = "clave-de-prueba-de-auth-service-con-mas-de-64-bytes-para-hs512-0123456789";
	private static final String OTRO_SECRETO = "otra-clave-de-prueba-distinta-tambien-con-mas-de-64-bytes-para-hs512-987";
	private static final long ACCESS_MS = 900_000;
	private static final long REFRESH_MS = 604_800_000;

	@Mock
	private AuthenticationManager authenticationManager;

	@Mock
	private UsuarioRepository usuarioRepository;

	private final JwtTokenProvider tokens = new JwtTokenProvider(SECRETO, ACCESS_MS, REFRESH_MS);

	private AuthService service;

	private Usuario juana;

	@BeforeEach
	void setUp() {
		service = new AuthService(authenticationManager, usuarioRepository, tokens);
		juana = Datos.cliente(7L);
	}

	// ---------------------------------------------------------------- login

	@Test
	void loginConCredencialesValidasDevuelveUnAccessYUnRefreshDelUsuario() {
		when(usuarioRepository.findByEmail("juana7@ejemplo.com")).thenReturn(Optional.of(juana));

		AuthResponse respuesta = service.login(new LoginRequest("juana7@ejemplo.com", "secreta123"));

		assertThat(respuesta.tokenType()).isEqualTo("Bearer");
		assertThat(respuesta.expiraEnSegundos()).isEqualTo(900);
		assertThat(respuesta.usuario().id()).isEqualTo(7L);
		assertThat(respuesta.usuario().email()).isEqualTo("juana7@ejemplo.com");
		assertThat(tokens.validarToken(respuesta.accessToken())).isTrue();
		assertThat(tokens.esRefreshToken(respuesta.accessToken())).isFalse();
		assertThat(tokens.getUsuarioIdDelToken(respuesta.accessToken())).isEqualTo(7L);
		assertThat(tokens.validarToken(respuesta.refreshToken())).isTrue();
		assertThat(tokens.esRefreshToken(respuesta.refreshToken())).isTrue();
		assertThat(tokens.getUsuarioIdDelToken(respuesta.refreshToken())).isEqualTo(7L);
	}

	@Test
	void elEmailSeNormalizaAntesDeAutenticarYDeBuscarAlUsuario() {
		when(usuarioRepository.findByEmail("juana7@ejemplo.com")).thenReturn(Optional.of(juana));

		service.login(new LoginRequest("  Juana7@Ejemplo.COM ", "secreta123"));

		ArgumentCaptor<UsernamePasswordAuthenticationToken> pedido =
				ArgumentCaptor.forClass(UsernamePasswordAuthenticationToken.class);
		verify(authenticationManager).authenticate(pedido.capture());
		assertThat(pedido.getValue().getPrincipal()).isEqualTo("juana7@ejemplo.com");
		assertThat(pedido.getValue().getCredentials()).isEqualTo("secreta123");
	}

	static Stream<Arguments> fallosDeAutenticacion() {
		return Stream.of(
				Arguments.of(new BadCredentialsException("password incorrecta")),
				Arguments.of(new DisabledException("cuenta desactivada")),
				Arguments.of(new LockedException("cuenta bloqueada")));
	}

	@ParameterizedTest
	@MethodSource("fallosDeAutenticacion")
	void unLoginFallidoDaSiempreElMismo401SinDecirPorQue(AuthenticationException motivo) {
		when(authenticationManager.authenticate(any())).thenThrow(motivo);

		assertThatThrownBy(() -> service.login(new LoginRequest("juana7@ejemplo.com", "mala")))
				.isInstanceOfSatisfying(ResponseStatusException.class, ex -> {
					assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
					assertThat(ex.getReason()).isEqualTo("credenciales invalidas");
				});
		verify(usuarioRepository, never()).findByEmail(any());
	}

	@Test
	void siElUsuarioDesaparecioDespuesDeAutenticarDa401() {
		when(usuarioRepository.findByEmail("juana7@ejemplo.com")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.login(new LoginRequest("juana7@ejemplo.com", "secreta123")))
				.isInstanceOfSatisfying(ResponseStatusException.class, ex -> {
					assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
					assertThat(ex.getReason()).isEqualTo("credenciales invalidas");
				});
	}

	// ---------------------------------------------------------------- refresh

	@Test
	void unRefreshValidoDeUnUsuarioActivoDevuelveTokensNuevos() {
		when(usuarioRepository.findById(7L)).thenReturn(Optional.of(juana));

		AuthResponse respuesta = service.refresh(new RefreshRequest(tokens.generarRefreshToken(juana)));

		assertThat(respuesta.usuario().id()).isEqualTo(7L);
		assertThat(tokens.validarToken(respuesta.accessToken())).isTrue();
		assertThat(tokens.esRefreshToken(respuesta.accessToken())).isFalse();
		assertThat(tokens.esRefreshToken(respuesta.refreshToken())).isTrue();
	}

	@Test
	void unAccessTokenNoSirveComoRefresh() {
		String access = tokens.generarAccessToken(juana);

		assertRefreshRechazado(access, HttpStatus.UNAUTHORIZED, "refresh token invalido");
		verify(usuarioRepository, never()).findById(any());
	}

	static Stream<Arguments> refreshInvalidos() {
		Usuario juana = Datos.cliente(7L);
		return Stream.of(
				Arguments.of("no es un jwt", "basura"),
				Arguments.of("firmado con otra clave",
						new JwtTokenProvider(OTRO_SECRETO, ACCESS_MS, REFRESH_MS).generarRefreshToken(juana)),
				Arguments.of("vencido", new JwtTokenProvider(SECRETO, ACCESS_MS, -1_000).generarRefreshToken(juana)));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("refreshInvalidos")
	void unRefreshInvalidoDa401SinTocarLaBase(String caso, String token) {
		assertRefreshRechazado(token, HttpStatus.UNAUTHORIZED, "refresh token invalido");
		verify(usuarioRepository, never()).findById(any());
	}

	@Test
	void elRefreshDeUnUsuarioQueYaNoExisteDa401() {
		when(usuarioRepository.findById(7L)).thenReturn(Optional.empty());

		assertRefreshRechazado(tokens.generarRefreshToken(juana), HttpStatus.UNAUTHORIZED, "refresh token invalido");
	}

	@Test
	void unUsuarioDesactivadoNoRenuevaSuSesionAunqueSuRefreshSigaVigente() {
		String refresh = tokens.generarRefreshToken(juana);
		juana.desactivar();
		when(usuarioRepository.findById(7L)).thenReturn(Optional.of(juana));

		assertRefreshRechazado(refresh, HttpStatus.FORBIDDEN, "el usuario esta inactivo");
	}

	private void assertRefreshRechazado(String token, HttpStatus status, String motivo) {
		assertThatThrownBy(() -> service.refresh(new RefreshRequest(token)))
				.isInstanceOfSatisfying(ResponseStatusException.class, ex -> {
					assertThat(ex.getStatusCode()).isEqualTo(status);
					assertThat(ex.getReason()).isEqualTo(motivo);
				});
	}
}

package com.mediconecta.modulos.usuario.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.usuario.dto.UsuarioRequest;
import com.mediconecta.modulos.usuario.dto.UsuarioResponse;
import com.mediconecta.modulos.usuario.dto.UsuarioUpdateRequest;
import com.mediconecta.modulos.usuario.entity.Rol;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.seguridad.UserPrincipal;
import com.mediconecta.testutil.Datos;

/**
 * Altas, ediciones y lectura de usuarios con sus reglas de seguridad: password fuerte para el
 * personal, SUPERADMIN intocable desde el panel y "solo el propio usuario o un admin" al leer datos.
 * Los tests con la app levantada (AltaDeAdminsTest, RolSuperadminTest) prueban lo mismo por HTTP;
 * aca se prueba cada regla aislada y rapido.
 */
@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

	private static final String FUERTE = "clave12segura";

	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private PasswordEncoder passwordEncoder;

	private UsuarioService service;
	private UserPrincipal admin;

	@BeforeEach
	void setUp() {
		service = new UsuarioService(usuarioRepository, passwordEncoder);
		admin = UserPrincipal.desde(Datos.admin(99L));
	}

	private static UsuarioRequest alta(String email, String password, String dni, Rol rol) {
		return new UsuarioRequest("  Ana ", " Gomez  ", email, password, dni, "  ", rol);
	}

	private static UserPrincipal principal(long id, Rol rol) {
		return new UserPrincipal(id, "x" + id + "@ejemplo.com", "hash", rol, true);
	}

	private void seGuarda() {
		when(passwordEncoder.encode(any())).thenAnswer(inv -> "{bcrypt}" + inv.getArgument(0));
		when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> Datos.conId(inv.getArgument(0), 50L));
	}

	private Usuario existe(Usuario usuario) {
		when(usuarioRepository.findById(usuario.getId())).thenReturn(Optional.of(usuario));
		return usuario;
	}

	private static void assertStatus(ThrowingCallable accion, HttpStatus status, String mensaje) {
		assertThatThrownBy(accion)
				.isInstanceOf(ResponseStatusException.class)
				.hasMessageContaining(mensaje)
				.satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(status));
	}

	// ------------------------------------------------------------------ crear (desde el panel)

	@Test
	void crearNormalizaLosDatosYGuardaLaPasswordHasheada() {
		seGuarda();

		UsuarioResponse creado = service.crear(admin, alta("  Ana.Gomez@Ejemplo.COM ", FUERTE, " 30111222 ", Rol.OPERADOR));

		ArgumentCaptor<Usuario> guardado = ArgumentCaptor.forClass(Usuario.class);
		verify(usuarioRepository).save(guardado.capture());
		Usuario u = guardado.getValue();
		assertThat(u.getNombre()).isEqualTo("Ana");
		assertThat(u.getApellido()).isEqualTo("Gomez");
		assertThat(u.getEmail()).isEqualTo("ana.gomez@ejemplo.com");
		assertThat(u.getDni()).isEqualTo("30111222");
		assertThat(u.getTelefono()).as("un telefono en blanco queda null").isNull();
		assertThat(u.getRol()).isEqualTo(Rol.OPERADOR);
		assertThat(u.getPasswordHash()).isEqualTo("{bcrypt}" + FUERTE).isNotEqualTo(FUERTE);
		assertThat(creado.id()).isEqualTo(50L);
		assertThat(creado.email()).isEqualTo("ana.gomez@ejemplo.com");
		assertThat(creado.activo()).isTrue();
		verify(usuarioRepository).existsByEmail("ana.gomez@ejemplo.com");
		verify(usuarioRepository).existsByDni("30111222");
	}

	@Test
	void nadieCreaUnSuperadminDesdeElPanel() {
		assertStatus(() -> service.crear(admin, alta("s@ejemplo.com", FUERTE, null, Rol.SUPERADMIN)),
				HttpStatus.FORBIDDEN, "SUPERADMIN");
		verify(usuarioRepository, never()).save(any());
	}

	/** Al personal del panel se le pide al menos 12 caracteres, con letras y numeros. */
	@ParameterizedTest(name = "\"{0}\" -> fuerte: {1}")
	@CsvSource({
			"abcdef123456,  true",
			"abcdef12345,   false",
			"abcdefghijkl,  false",
			"123456789012,  false",
			"clave-muy-larga-2026, true" })
	void elPersonalNecesitaUnaPasswordFuerte(String password, boolean fuerte) {
		UsuarioRequest pedido = alta("op@ejemplo.com", password, null, Rol.ADMIN);
		if (fuerte) {
			seGuarda();
			assertThat(service.crear(admin, pedido).rol()).isEqualTo(Rol.ADMIN);
		} else {
			assertStatus(() -> service.crear(admin, pedido), HttpStatus.BAD_REQUEST, "al menos 12 caracteres");
			verify(usuarioRepository, never()).save(any());
		}
	}

	@ParameterizedTest(name = "rol {0} con password debil -> 400")
	@EnumSource(value = Rol.class, names = { "ADMIN", "OPERADOR", "FINANZAS", "AUDITOR" })
	void laReglaDePasswordFuerteValeParaTodoElPersonal(Rol rol) {
		assertStatus(() -> service.crear(admin, alta("p@ejemplo.com", "corta123", null, rol)), HttpStatus.BAD_REQUEST,
				"al menos 12 caracteres");
	}

	@Test
	void unClienteCreadoDesdeElPanelSoloNecesitaElMinimoGeneral() {
		seGuarda();

		assertThat(service.crear(admin, alta("c@ejemplo.com", "corta123", null, Rol.CLIENTE)).rol()).isEqualTo(Rol.CLIENTE);
	}

	@Test
	void unEmailRepetidoDa409AunqueVengaConOtrasMayusculas() {
		when(usuarioRepository.existsByEmail("ana@ejemplo.com")).thenReturn(true);

		assertStatus(() -> service.crear(admin, alta(" ANA@ejemplo.com", FUERTE, null, Rol.ADMIN)), HttpStatus.CONFLICT,
				"ya existe un usuario con ese email");
		verify(usuarioRepository, never()).save(any());
	}

	@Test
	void unDniRepetidoDa409() {
		when(usuarioRepository.existsByDni("30111222")).thenReturn(true);

		assertStatus(() -> service.crear(admin, alta("nueva@ejemplo.com", FUERTE, "30111222", Rol.ADMIN)),
				HttpStatus.CONFLICT, "ya existe un usuario con ese dni");
		verify(usuarioRepository, never()).save(any());
	}

	/** El dni es opcional: vacio queda null y no se busca duplicado. */
	@ParameterizedTest(name = "dni \"{0}\" -> null")
	@NullAndEmptySource
	@ValueSource(strings = { "   " })
	void sinDniNoSeBuscanDuplicados(String dni) {
		seGuarda();

		UsuarioResponse creado = service.crear(admin, alta("sin-dni@ejemplo.com", FUERTE, dni, Rol.ADMIN));

		assertThat(creado.dni()).isNull();
		verify(usuarioRepository, never()).existsByDni(any());
	}

	// ------------------------------------------------------------------ registro publico

	@Test
	void elRegistroPublicoSiempreCreaUnCliente() {
		seGuarda();

		Usuario cliente = service.registrarCliente("Juan", "Perez", "Juan@Ejemplo.com", "password123", null, "  11-5555 ");

		assertThat(cliente.getRol()).isEqualTo(Rol.CLIENTE);
		assertThat(cliente.getEmail()).isEqualTo("juan@ejemplo.com");
		assertThat(cliente.getTelefono()).isEqualTo("11-5555");
	}

	// ------------------------------------------------------------------ lectura

	@Test
	void listarYObtenerPorId() {
		Usuario juana = existe(Datos.cliente(10L));
		when(usuarioRepository.findAll()).thenReturn(List.of(juana, Datos.admin(99L)));
		when(usuarioRepository.findById(11L)).thenReturn(Optional.empty());

		assertThat(service.listar()).extracting(UsuarioResponse::id).containsExactly(10L, 99L);
		assertThat(service.obtenerPorId(10L).email()).isEqualTo("juana10@ejemplo.com");
		assertStatus(() -> service.obtenerPorId(11L), HttpStatus.NOT_FOUND, "usuario no encontrado");
	}

	@ParameterizedTest(name = "{0} viendo a otro usuario -> puede: {1}")
	@CsvSource({ "CLIENTE, false", "AUDITOR, false", "OPERADOR, false", "FINANZAS, false", "ADMIN, true",
			"SUPERADMIN, true" })
	void soloUnAdminVeLosDatosDeOtroUsuario(Rol rol, boolean puede) {
		UserPrincipal solicitante = principal(20L, rol);
		if (puede) {
			existe(Datos.cliente(10L));
			assertThat(service.obtenerPorId(solicitante, 10L).id()).isEqualTo(10L);
		} else {
			assertStatus(() -> service.obtenerPorId(solicitante, 10L), HttpStatus.FORBIDDEN, "de otro usuario");
			// Ni siquiera se busca: asi un id inexistente y uno ajeno responden igual (no se pueden enumerar).
			verify(usuarioRepository, never()).findById(any());
		}
	}

	@Test
	void unClienteVeSusPropiosDatos() {
		existe(Datos.cliente(10L));

		assertThat(service.obtenerPorId(principal(10L, Rol.CLIENTE), 10L).email()).isEqualTo("juana10@ejemplo.com");
	}

	// ------------------------------------------------------------------ actualizar

	@Test
	void actualizarCambiaLosDatosEditables() {
		Usuario juana = existe(Datos.cliente(10L));
		when(usuarioRepository.existsByDni("40999888")).thenReturn(false);

		UsuarioResponse editado = service.actualizar(10L,
				new UsuarioUpdateRequest(" Juana Maria ", " Perez ", " 40999888 ", " 11-4444 ", Rol.CLIENTE));

		assertThat(editado.nombre()).isEqualTo("Juana Maria");
		assertThat(juana.getApellido()).isEqualTo("Perez");
		assertThat(juana.getDni()).isEqualTo("40999888");
		assertThat(juana.getTelefono()).isEqualTo("11-4444");
		assertThat(juana.getRol()).isEqualTo(Rol.CLIENTE);
		assertThat(juana.getEmail()).as("el email no se edita aca").isEqualTo("juana10@ejemplo.com");
	}

	@Test
	void alPersonalDelPanelSeLeCambiaElRol() {
		Usuario ana = existe(Datos.admin(12L));

		service.actualizar(12L, new UsuarioUpdateRequest("Ana", "Admin", null, null, Rol.AUDITOR));

		assertThat(ana.getRol()).isEqualTo(Rol.AUDITOR);
	}

	@ParameterizedTest
	@EnumSource(value = Rol.class, names = { "OPERADOR", "FINANZAS", "AUDITOR", "ADMIN" })
	void unClienteNoPasaAlPanelCambiandoleElRol(Rol rolDelPanel) {
		// Defecto D-21: el cliente tiene la password de 8 caracteres del registro, mas debil
		// que la que se le exige al personal. Pasarlo al panel asi dejaba un ADMIN debil.
		Usuario juana = existe(Datos.cliente(10L));

		assertStatus(() -> service.actualizar(10L, new UsuarioUpdateRequest("Juana", "Perez", null, null, rolDelPanel)),
				HttpStatus.CONFLICT, "password fuerte");
		assertThat(juana.getRol()).isEqualTo(Rol.CLIENTE);
	}

	@Test
	void actualizarAUnDniDeOtroUsuarioDa409() {
		Usuario juana = existe(Datos.cliente(10L));
		when(usuarioRepository.existsByDni("40999888")).thenReturn(true);

		assertStatus(() -> service.actualizar(10L, new UsuarioUpdateRequest("J", "P", "40999888", null, Rol.CLIENTE)),
				HttpStatus.CONFLICT, "ya existe un usuario con ese dni");
		assertThat(juana.getNombre()).isEqualTo("Juana");
	}

	@Test
	void guardarConElMismoDniNoEsUnDuplicado() {
		Usuario juana = existe(Datos.cliente(10L));
		juana.actualizarDatos("Juana", "Perez", "30111222", null, Rol.CLIENTE);

		service.actualizar(10L, new UsuarioUpdateRequest("Juana", "Perez", "30111222", "", Rol.CLIENTE));

		assertThat(juana.getDni()).isEqualTo("30111222");
		assertThat(juana.getTelefono()).isNull();
		verify(usuarioRepository, never()).existsByDni(any());
	}

	@Test
	void nadieSeAsignaSuperadminEditando() {
		assertStatus(() -> service.actualizar(10L, new UsuarioUpdateRequest("J", "P", null, null, Rol.SUPERADMIN)),
				HttpStatus.FORBIDDEN, "SUPERADMIN");
		verify(usuarioRepository, never()).findById(any());
	}

	@Test
	void unSuperadminNoSeEditaDesdeElPanel() {
		Usuario superadmin = existe(Datos.conId(new Usuario("Su", "Per", "su@ejemplo.com", "h", null, null,
				Rol.SUPERADMIN), 1L));

		assertStatus(() -> service.actualizar(1L, new UsuarioUpdateRequest("X", "Y", null, null, Rol.CLIENTE)),
				HttpStatus.FORBIDDEN, "no se modifica");
		assertThat(superadmin.getRol()).isEqualTo(Rol.SUPERADMIN);
		assertThat(superadmin.getNombre()).isEqualTo("Su");
	}

	@Test
	void actualizarUnUsuarioInexistenteDa404() {
		when(usuarioRepository.findById(11L)).thenReturn(Optional.empty());

		assertStatus(() -> service.actualizar(11L, new UsuarioUpdateRequest("J", "P", null, null, Rol.CLIENTE)),
				HttpStatus.NOT_FOUND, "usuario no encontrado");
	}

	// ------------------------------------------------------------------ desactivar y cuentas de prueba

	@Test
	void desactivarEsUnaBajaLogica() {
		Usuario juana = existe(Datos.cliente(10L));

		service.desactivar(10L);

		assertThat(juana.isActivo()).isFalse();
		verify(usuarioRepository, never()).delete(any());
	}

	@Test
	void unSuperadminNoSeDesactivaNiSeMarcaComoPrueba() {
		Usuario superadmin = existe(Datos.conId(new Usuario("Su", "Per", "su@ejemplo.com", "h", null, null,
				Rol.SUPERADMIN), 1L));

		assertStatus(() -> service.desactivar(1L), HttpStatus.FORBIDDEN, "no se modifica");
		assertStatus(() -> service.marcarPrueba(1L, true), HttpStatus.FORBIDDEN, "no se modifica");
		assertThat(superadmin.isActivo()).isTrue();
		assertThat(superadmin.isEsPrueba()).isFalse();
	}

	@Test
	void marcarYDesmarcarUnaCuentaDePrueba() {
		Usuario juana = existe(Datos.cliente(10L));

		assertThat(service.marcarPrueba(10L, true).esPrueba()).isTrue();
		assertThat(juana.isEsPrueba()).isTrue();
		assertThat(service.marcarPrueba(10L, false).esPrueba()).isFalse();
	}

	@Test
	void desactivarOMarcarUnUsuarioInexistenteDa404() {
		when(usuarioRepository.findById(11L)).thenReturn(Optional.empty());

		assertStatus(() -> service.desactivar(11L), HttpStatus.NOT_FOUND, "usuario no encontrado");
		assertStatus(() -> service.marcarPrueba(11L, true), HttpStatus.NOT_FOUND, "usuario no encontrado");
	}
}

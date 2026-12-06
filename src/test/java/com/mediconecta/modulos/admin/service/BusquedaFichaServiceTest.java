package com.mediconecta.modulos.admin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.admin.dto.AdminDto.BusquedaResponse;
import com.mediconecta.modulos.admin.dto.AdminDto.FichaBicicletaResponse;
import com.mediconecta.modulos.admin.dto.AdminDto.FichaUsuarioResponse;
import com.mediconecta.modulos.admin.dto.AdminDto.ResultadoBusqueda;
import com.mediconecta.modulos.almacen.repository.AlmacenRepository;
import com.mediconecta.modulos.auditoria.entity.RegistroAuditoria;
import com.mediconecta.modulos.auditoria.repository.RegistroAuditoriaRepository;
import com.mediconecta.modulos.cupon.entity.Cupon;
import com.mediconecta.modulos.cupon.entity.TipoCupon;
import com.mediconecta.modulos.cupon.repository.CuponRepository;
import com.mediconecta.modulos.estacion.entity.Anclaje;
import com.mediconecta.modulos.estacion.repository.EstacionRepository;
import com.mediconecta.modulos.flota.entity.Bicicleta;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.mantenimiento.entity.OrdenReparacion;
import com.mediconecta.modulos.mantenimiento.entity.TipoOrden;
import com.mediconecta.modulos.mantenimiento.repository.OrdenReparacionRepository;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.membresia.repository.MembresiaRepository;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.repository.PagoRepository;
import com.mediconecta.modulos.strike.entity.Strike;
import com.mediconecta.modulos.strike.repository.StrikeRepository;
import com.mediconecta.modulos.tickets.entity.CategoriaTicket;
import com.mediconecta.modulos.tickets.entity.Ticket;
import com.mediconecta.modulos.tickets.repository.TicketRepository;
import com.mediconecta.modulos.usuario.entity.BloqueoCuenta;
import com.mediconecta.modulos.usuario.entity.Rol;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.BloqueoCuentaRepository;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.modulos.viaje.entity.Viaje;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;
import com.mediconecta.testutil.Datos;

/** Buscador global del panel y fichas 360 de usuario y de bici. */
@ExtendWith(MockitoExtension.class)
class BusquedaFichaServiceTest {

	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private BicicletaRepository bicicletaRepository;
	@Mock
	private EstacionRepository estacionRepository;
	@Mock
	private AlmacenRepository almacenRepository;
	@Mock
	private PagoRepository pagoRepository;
	@Mock
	private ViajeRepository viajeRepository;
	@Mock
	private CuponRepository cuponRepository;
	@Mock
	private MembresiaRepository membresiaRepository;
	@Mock
	private SuscripcionUsuarioRepository suscripcionRepository;
	@Mock
	private BloqueoCuentaRepository bloqueoRepository;
	@Mock
	private StrikeRepository strikeRepository;
	@Mock
	private TicketRepository ticketRepository;
	@Mock
	private OrdenReparacionRepository ordenRepository;
	@Mock
	private RegistroAuditoriaRepository auditoriaRepository;

	private BusquedaFichaService service;
	private Usuario cliente;

	@BeforeEach
	void setUp() {
		service = new BusquedaFichaService(usuarioRepository, bicicletaRepository, estacionRepository, almacenRepository,
				pagoRepository, viajeRepository, cuponRepository, membresiaRepository, suscripcionRepository,
				bloqueoRepository, strikeRepository, ticketRepository, ordenRepository, auditoriaRepository);
		cliente = Datos.cliente(10L);
	}

	// ------------------------------------------------------------------ buscador

	@ParameterizedTest(name = "texto [{0}]")
	@NullSource
	@ValueSource(strings = { "", "   ", "a", "  a  " })
	void conMenosDeDosLetrasNoSeBuscaNada(String texto) {
		BusquedaResponse respuesta = service.buscar(texto);

		assertThat(respuesta.resultados()).isEmpty();
		assertThat(respuesta.q()).isEqualTo(texto == null ? "" : texto.trim());
		verifyNoInteractions(usuarioRepository, bicicletaRepository, estacionRepository, almacenRepository,
				pagoRepository, viajeRepository, cuponRepository, membresiaRepository);
	}

	@Test
	void conDosLetrasYaSeBuscaYElTextoLlegaRecortado() {
		BusquedaResponse respuesta = service.buscar("  pb ");

		assertThat(respuesta.q()).isEqualTo("pb");
		verify(usuarioRepository)
				.findTop8ByEmailContainingIgnoreCaseOrNombreContainingIgnoreCaseOrApellidoContainingIgnoreCaseOrDniContaining(
						"pb", "pb", "pb", "pb");
		verify(bicicletaRepository).findTop8ByCodigoContainingIgnoreCase("pb");
		verify(pagoRepository).findTop5ByReferenciaPasarelaContainingIgnoreCaseOrReferenciaExternaContainingIgnoreCase("pb", "pb");
	}

	@Test
	void unTextoBuscaEnTodasLasEntidadesYArmaTituloDetalleYRuta() {
		Bicicleta bici = Datos.conId(new Bicicleta("PB-001", Datos.almacen(3L)), 1L);
		Pago pagoConRef = Datos.conId(new Pago(cliente, null, null, ConceptoPago.TIEMPO_EXTRA, BigDecimal.TEN), 8L);
		pagoConRef.confirmar("MP-777");
		when(usuarioRepository
				.findTop8ByEmailContainingIgnoreCaseOrNombreContainingIgnoreCaseOrApellidoContainingIgnoreCaseOrDniContaining(
						"pb", "pb", "pb", "pb")).thenReturn(List.of(cliente));
		when(bicicletaRepository.findTop8ByCodigoContainingIgnoreCase("pb")).thenReturn(List.of(bici));
		when(estacionRepository.findTop8ByNombreContainingIgnoreCaseOrDireccionContainingIgnoreCase("pb", "pb"))
				.thenReturn(List.of(Datos.anclajeLibre(1L).getEstacion()));
		when(almacenRepository.findTop5ByNombreContainingIgnoreCaseOrDireccionContainingIgnoreCase("pb", "pb"))
				.thenReturn(List.of(Datos.almacen(3L)));
		when(membresiaRepository.findTop5ByNombreContainingIgnoreCase("pb")).thenReturn(List.of(Datos.membresia()));
		when(cuponRepository.findTop5ByCodigoContainingIgnoreCase("pb")).thenReturn(List.of(
				Datos.conId(new Cupon("verano10", null, TipoCupon.PORCENTAJE, BigDecimal.TEN, null, null, null, null), 4L)));
		when(pagoRepository.findTop5ByReferenciaPasarelaContainingIgnoreCaseOrReferenciaExternaContainingIgnoreCase("pb", "pb"))
				.thenReturn(List.of(pagoConRef));

		List<ResultadoBusqueda> r = service.buscar("pb").resultados();

		assertThat(r).containsExactly(
				new ResultadoBusqueda("USUARIO", 10L, "Juana Perez", "juana10@ejemplo.com · CLIENTE", "/admin/usuarios/10"),
				new ResultadoBusqueda("BICICLETA", 1L, "PB-001", "Bicicleta · DESACTIVADA", "/admin/bicicletas/1"),
				new ResultadoBusqueda("ESTACION", 1L, "Plaza de Mayo", "Av. Rivadavia 100", "/admin/estaciones"),
				new ResultadoBusqueda("ALMACEN", 3L, "Deposito", "Calle 1", "/admin/almacenes"),
				new ResultadoBusqueda("PLAN", 1L, "Pase diario", "Plan · $1000", "/admin/membresias"),
				new ResultadoBusqueda("CUPON", 4L, "VERANO10", "Cupón", "/admin/cupones"),
				new ResultadoBusqueda("PAGO", 8L, "Pago #8", "Ref. MP-777", "/admin/pagos?q=8"));
		// "pb" no es un numero: no se busca un pago ni un viaje por id.
		verify(pagoRepository, never()).findById(anyLong());
		verify(viajeRepository, never()).findById(anyLong());
	}

	@Test
	void unPagoSinReferenciaDeLaPasarelaMuestraLaExterna() {
		Pago pago = Datos.conId(new Pago(cliente, null, null, ConceptoPago.TIEMPO_EXTRA, BigDecimal.TEN), 8L);
		String externa = pago.asegurarReferenciaExterna();
		when(pagoRepository.findTop5ByReferenciaPasarelaContainingIgnoreCaseOrReferenciaExternaContainingIgnoreCase("pb-8", "pb-8"))
				.thenReturn(List.of(pago));

		List<ResultadoBusqueda> r = service.buscar("pb-8").resultados();

		assertThat(r).extracting(ResultadoBusqueda::detalle).containsExactly("Ref. " + externa);
	}

	@Test
	void unNumeroBuscaTambienElPagoYElViajeConEseId() {
		Pago pago = Datos.conId(new Pago(cliente, null, null, ConceptoPago.TIEMPO_EXTRA, new BigDecimal("150")), 42L);
		Viaje viaje = Datos.viajeEnCurso(42L, cliente, 5);
		when(pagoRepository.findById(42L)).thenReturn(Optional.of(pago));
		when(viajeRepository.findById(42L)).thenReturn(Optional.of(viaje));

		List<ResultadoBusqueda> r = service.buscar(" 42 ").resultados();

		assertThat(r).containsExactly(
				new ResultadoBusqueda("PAGO", 42L, "Pago #42", "juana10@ejemplo.com · $150 · PENDIENTE", "/admin/pagos?q=42"),
				new ResultadoBusqueda("VIAJE", 42L, "Viaje #42", "juana10@ejemplo.com · bici PB-001",
						"/admin/datos?tab=viajes&q=42"));
	}

	// Defecto encontrado con este test: un pago que paso por Mercado Pago tiene referencia externa
	// "PB-{id}-...", asi que buscar su numero lo encontraba por id y otra vez por referencia.
	@Test
	void unPagoQueCoincidePorNumeroYPorReferenciaApareceUnaSolaVez() {
		Pago pago = Datos.conId(new Pago(cliente, null, null, ConceptoPago.TIEMPO_EXTRA, new BigDecimal("150")), 42L);
		pago.asegurarReferenciaExterna();
		Pago otro = Datos.conId(new Pago(cliente, null, null, ConceptoPago.TIEMPO_EXTRA, BigDecimal.TEN), 7L);
		otro.confirmar("MP-994212");
		when(pagoRepository.findById(42L)).thenReturn(Optional.of(pago));
		when(pagoRepository.findTop5ByReferenciaPasarelaContainingIgnoreCaseOrReferenciaExternaContainingIgnoreCase("42", "42"))
				.thenReturn(List.of(pago, otro));

		List<ResultadoBusqueda> r = service.buscar("42").resultados();

		assertThat(r).filteredOn(x -> x.tipo().equals("PAGO")).extracting(ResultadoBusqueda::titulo)
				.containsExactly("Pago #42", "Pago #7");
	}

	@Test
	void unNumeroQueNoEsNiPagoNiViajeNoAgregaResultados() {
		when(pagoRepository.findById(42L)).thenReturn(Optional.empty());
		when(viajeRepository.findById(42L)).thenReturn(Optional.empty());

		assertThat(service.buscar("42").resultados()).isEmpty();
	}

	// ------------------------------------------------------------------ ficha de usuario

	@Test
	void laFichaDeUnUsuarioInexistenteDevuelve404() {
		when(usuarioRepository.findById(10L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.fichaUsuario(10L))
				.isInstanceOfSatisfying(ResponseStatusException.class,
						e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND))
				.hasMessageContaining("usuario no encontrado");
	}

	@Test
	void laFichaDeUsuarioJuntaTodoYCalculaLosTotales() {
		Instant ahora = Instant.now();
		SuscripcionUsuario vieja = Datos.conId(new SuscripcionUsuario(cliente, Datos.membresia(),
				ahora.minus(Duration.ofDays(60)), ahora.minus(Duration.ofDays(30))), 1L);
		vieja.vencer();
		SuscripcionUsuario actual = Datos.conId(new SuscripcionUsuario(cliente, Datos.membresia(),
				ahora.minus(Duration.ofDays(5)), ahora.plus(Duration.ofDays(25))), 2L);
		BloqueoCuenta bloqueo = new BloqueoCuenta(cliente, "acumulo 3 strikes activos");

		Viaje viaje = Datos.viajeEnCurso(7L, cliente, 10);
		Strike activo = Datos.conId(new Strike(cliente, viaje), 5L);
		activo.asociarPago(Datos.conId(new Pago(cliente, viaje, null, ConceptoPago.TIEMPO_EXTRA, new BigDecimal("150")), 30L));
		Strike otroActivo = Datos.conId(new Strike(cliente, viaje), 6L);
		Strike saldado = Datos.conId(new Strike(cliente, viaje), 8L);
		saldado.saldar();

		Pago pagado1 = pagoDe("100", true);
		Pago pagado2 = pagoDe("50", true);
		Pago pendiente = pagoDe("999", false);

		Ticket abierto = new Ticket(cliente, null, CategoriaTicket.ANCLAJE, "no traba");
		Ticket enChat = new Ticket(cliente, null, CategoriaTicket.PAGO, "me cobraron dos veces");
		enChat.tomar(Datos.admin(99L));
		Ticket resuelto = new Ticket(cliente, null, CategoriaTicket.OTRO, "ya esta");
		resuelto.resolver();

		RegistroAuditoria registro = new RegistroAuditoria(99L, "ana99@ejemplo.com", "DESBLOQUEAR_CUENTA", "USUARIO", 10L,
				"Cuenta desbloqueada", "pago");

		when(usuarioRepository.findById(10L)).thenReturn(Optional.of(cliente));
		when(suscripcionRepository.findByUsuarioId(10L)).thenReturn(List.of(vieja, actual));
		when(bloqueoRepository.findByUsuarioIdAndActivoTrue(10L)).thenReturn(Optional.of(bloqueo));
		when(strikeRepository.findByUsuarioIdOrderByFechaGeneracionDesc(10L)).thenReturn(List.of(activo, otroActivo, saldado));
		when(pagoRepository.findByUsuarioIdOrderByFechaCreacionDesc(10L)).thenReturn(List.of(pagado1, pagado2, pendiente));
		when(ticketRepository.findByUsuarioIdOrderByFechaCreacionDesc(10L)).thenReturn(List.of(abierto, enChat, resuelto));
		when(viajeRepository.countByUsuarioId(10L)).thenReturn(7L);
		when(viajeRepository.findTop15ByUsuarioIdOrderByFechaInicioDesc(10L)).thenReturn(List.of(viaje));
		when(auditoriaRepository.buscar("USUARIO", null, 10L, null, PageRequest.of(0, 20)))
				.thenReturn(new PageImpl<>(List.of(registro)));

		FichaUsuarioResponse ficha = service.fichaUsuario(10L);

		assertThat(ficha.usuario().email()).isEqualTo("juana10@ejemplo.com");
		assertThat(ficha.usuario().rol()).isEqualTo(Rol.CLIENTE);
		assertThat(ficha.usuario().activo()).isTrue();
		// Las suscripciones van de la mas nueva a la mas vieja, y la vigente es la ACTIVA en fecha.
		assertThat(ficha.suscripciones()).extracting(s -> s.id()).containsExactly(2L, 1L);
		assertThat(ficha.planVigente().id()).isEqualTo(2L);
		assertThat(ficha.bloqueo().motivo()).isEqualTo("acumulo 3 strikes activos");
		assertThat(ficha.bloqueo().desde()).isEqualTo(bloqueo.getFechaBloqueo());

		assertThat(ficha.strikes()).extracting(s -> s.estado()).containsExactly("ACTIVO", "ACTIVO", "SALDADO");
		assertThat(ficha.strikes().get(0).viajeId()).isEqualTo(7L);
		assertThat(ficha.strikes().get(0).monto()).isEqualByComparingTo("150");
		assertThat(ficha.strikes().get(0).pagoId()).isEqualTo(30L);
		assertThat(ficha.strikes().get(2).monto()).isNull();
		assertThat(ficha.strikes().get(2).pagoId()).isNull();

		// Solo suma lo PAGADO; cuenta solo los strikes ACTIVO y los tickets no RESUELTO.
		assertThat(ficha.totales().viajes()).isEqualTo(7L);
		assertThat(ficha.totales().totalPagado()).isEqualByComparingTo("150");
		assertThat(ficha.totales().strikesActivos()).isEqualTo(2L);
		assertThat(ficha.totales().ticketsAbiertos()).isEqualTo(2L);

		assertThat(ficha.viajes()).extracting(v -> v.id()).containsExactly(7L);
		assertThat(ficha.pagos()).hasSize(3);
		assertThat(ficha.tickets()).extracting(t -> t.estado()).containsExactly("ABIERTO", "EN_CHAT", "RESUELTO");
		assertThat(ficha.tickets().get(1).categoria()).isEqualTo("PAGO");
		assertThat(ficha.tickets().get(1).motivo()).isEqualTo("me cobraron dos veces");
		assertThat(ficha.auditoria()).extracting(a -> a.accion()).containsExactly("DESBLOQUEAR_CUENTA");
	}

	@Test
	void sinPlanVigenteNiBloqueoLaFichaLosDejaEnNull() {
		Instant ahora = Instant.now();
		SuscripcionUsuario vencidaEnFecha = new SuscripcionUsuario(cliente, Datos.membresia(),
				ahora.minus(Duration.ofDays(40)), ahora.minus(Duration.ofDays(10)));
		SuscripcionUsuario cancelada = new SuscripcionUsuario(cliente, Datos.membresia(),
				ahora.minus(Duration.ofDays(2)), ahora.plus(Duration.ofDays(28)));
		cancelada.cancelar();
		when(usuarioRepository.findById(10L)).thenReturn(Optional.of(cliente));
		when(suscripcionRepository.findByUsuarioId(10L)).thenReturn(List.of(vencidaEnFecha, cancelada));
		when(auditoriaRepository.buscar(any(), any(), any(), any(), any())).thenReturn(Page.empty());

		FichaUsuarioResponse ficha = service.fichaUsuario(10L);

		assertThat(ficha.planVigente()).isNull();
		assertThat(ficha.bloqueo()).isNull();
		assertThat(ficha.suscripciones()).hasSize(2);
		assertThat(ficha.totales().totalPagado()).isEqualByComparingTo("0");
		assertThat(ficha.totales().strikesActivos()).isZero();
		assertThat(ficha.totales().ticketsAbiertos()).isZero();
	}

	@Test
	void laFichaMuestraHasta15PagosYTicketsPeroLosTotalesCuentanTodos() {
		List<Pago> pagos = new ArrayList<>();
		IntStream.range(0, 20).forEach(i -> pagos.add(pagoDe("10", true)));
		List<Ticket> tickets = new ArrayList<>();
		IntStream.range(0, 20).forEach(i -> tickets.add(new Ticket(cliente, null, CategoriaTicket.OTRO, "ticket " + i)));
		when(usuarioRepository.findById(10L)).thenReturn(Optional.of(cliente));
		when(pagoRepository.findByUsuarioIdOrderByFechaCreacionDesc(10L)).thenReturn(pagos);
		when(ticketRepository.findByUsuarioIdOrderByFechaCreacionDesc(10L)).thenReturn(tickets);
		when(auditoriaRepository.buscar(any(), any(), any(), any(), any())).thenReturn(Page.empty());

		FichaUsuarioResponse ficha = service.fichaUsuario(10L);

		assertThat(ficha.pagos()).hasSize(15);
		assertThat(ficha.tickets()).hasSize(15);
		assertThat(ficha.tickets().get(0).motivo()).isEqualTo("ticket 0");
		assertThat(ficha.totales().totalPagado()).isEqualByComparingTo("200");
		assertThat(ficha.totales().ticketsAbiertos()).isEqualTo(20L);
	}

	// ------------------------------------------------------------------ ficha de bici

	@Test
	void laFichaDeUnaBiciInexistenteDevuelve404() {
		when(bicicletaRepository.findById(1L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.fichaBicicleta(1L))
				.isInstanceOfSatisfying(ResponseStatusException.class,
						e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND))
				.hasMessageContaining("bicicleta no encontrada");
	}

	static Stream<Arguments> ubicaciones() {
		Bicicleta anclada = Datos.conId(new Bicicleta("PB-001", Datos.almacen(3L)), 1L);
		anclada.anclarEn(Datos.anclajeLibre(4L));
		Bicicleta enAlmacen = Datos.conId(new Bicicleta("PB-001", Datos.almacen(3L)), 1L);
		Bicicleta enViaje = Datos.conId(new Bicicleta("PB-001", Datos.almacen(3L)), 1L);
		Anclaje origen = Datos.anclajeLibre(5L);
		enViaje.anclarEn(origen);
		enViaje.retirarDeAnclaje();
		return Stream.of(
				Arguments.of(anclada, "Dock 4 de Plaza de Mayo"),
				Arguments.of(enAlmacen, "Almacén Deposito"),
				Arguments.of(enViaje, "En la calle (en viaje)"));
	}

	@ParameterizedTest(name = "{1}")
	@MethodSource("ubicaciones")
	void laUbicacionDeLaBiciSaleDeSuAnclajeOSuAlmacen(Bicicleta bici, String ubicacion) {
		when(bicicletaRepository.findById(1L)).thenReturn(Optional.of(bici));
		when(auditoriaRepository.buscar(any(), any(), any(), any(), any())).thenReturn(Page.empty());

		assertThat(service.fichaBicicleta(1L).ubicacion()).isEqualTo(ubicacion);
	}

	@Test
	void laFichaDeBiciTraeViajesOrdenesYAuditoriaDeEsaBici() {
		Bicicleta bici = Datos.conId(new Bicicleta("PB-001", Datos.almacen(3L)), 1L);
		bici.moverAAlmacen(Datos.almacen(3L), EstadoBicicleta.EN_REPARACION);
		OrdenReparacion orden = Datos.conId(new OrdenReparacion(bici, TipoOrden.CORRECTIVO, "freno roto", Datos.admin(99L)), 11L);
		Viaje viaje = Datos.viajeEnCurso(7L, cliente, 10);
		RegistroAuditoria registro = new RegistroAuditoria(99L, "ana99@ejemplo.com", "ABRIR_ORDEN", "BICICLETA", 1L,
				"Orden abierta", null);
		when(bicicletaRepository.findById(1L)).thenReturn(Optional.of(bici));
		when(viajeRepository.countByBicicletaId(1L)).thenReturn(33L);
		when(viajeRepository.findTop15ByBicicletaIdOrderByFechaInicioDesc(1L)).thenReturn(List.of(viaje));
		when(ordenRepository.findByBicicletaIdOrderByFechaAperturaDesc(1L)).thenReturn(List.of(orden));
		when(auditoriaRepository.buscar("BICICLETA", null, 1L, null, PageRequest.of(0, 20)))
				.thenReturn(new PageImpl<>(List.of(registro)));

		FichaBicicletaResponse ficha = service.fichaBicicleta(1L);

		assertThat(ficha.codigo()).isEqualTo("PB-001");
		assertThat(ficha.estado()).isEqualTo(EstadoBicicleta.EN_REPARACION);
		assertThat(ficha.ubicacionDesde()).isEqualTo(bici.getUbicacionDesde());
		assertThat(ficha.viajesTotales()).isEqualTo(33L);
		assertThat(ficha.viajes()).extracting(v -> v.id()).containsExactly(7L);
		assertThat(ficha.ordenes()).extracting(o -> o.motivo()).containsExactly("freno roto");
		assertThat(ficha.auditoria()).extracting(a -> a.accion()).containsExactly("ABRIR_ORDEN");
	}

	// ------------------------------------------------------------------ helpers

	private Pago pagoDe(String monto, boolean pagado) {
		Pago pago = new Pago(cliente, null, null, ConceptoPago.TIEMPO_EXTRA, new BigDecimal(monto));
		if (pagado) {
			pago.confirmar("MP-" + monto);
		}
		return pago;
	}
}

package com.mediconecta.modulos.admin.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Page;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import com.mediconecta.modulos.admin.dto.AdminDto.SuscripcionAdminResponse;
import com.mediconecta.modulos.admin.dto.AdminDto.ViajeAdminResponse;
import com.mediconecta.modulos.almacen.entity.Almacen;
import com.mediconecta.modulos.estacion.entity.Anclaje;
import com.mediconecta.modulos.estacion.entity.Estacion;
import com.mediconecta.modulos.flota.entity.Bicicleta;
import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.membresia.entity.TipoMembresia;
import com.mediconecta.modulos.usuario.entity.Rol;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.viaje.entity.Viaje;

import jakarta.persistence.EntityManager;

/**
 * Los filtros de las tablas de Viajes y Suscripciones contra una base de verdad: son
 * Specifications (SQL armado en runtime), un mock no los probaria.
 *
 * Base H2 propia ("admin") y la misma configuracion que AdminSeguridadTest, para que Spring
 * reuse el contexto. Cada test corre en una transaccion que se revierte al final.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:admin;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Transactional
class DatosAdminListadoTest {

	@Autowired
	private DatosAdminService service;
	@Autowired
	private EntityManager em;

	// Segundos justos: H2 guarda microsegundos y los bordes de fecha se comparan por igualdad.
	private final Instant base = Instant.now().truncatedTo(ChronoUnit.SECONDS);

	/** Ana, en curso, hace 10 minutos. */
	private Viaje enCurso;
	/** Beto, hace 2 dias, 60 minutos con un plan de 30: se paso. */
	private Viaje excedido;
	/** Ana, hace 5 dias, 20 minutos. */
	private Viaje corto;
	private SuscripcionUsuario planDeAna;
	private SuscripcionUsuario planDeBeto;

	@BeforeEach
	void cargar() {
		Usuario ana = persistir(new Usuario("Ana", "Listado", "ana.listado@ejemplo.com", "hash", "90000001", "1", Rol.CLIENTE));
		Usuario beto = persistir(new Usuario("Beto", "Listado", "beto.listado@ejemplo.com", "hash", "90000002", "2", Rol.CLIENTE));
		Almacen almacen = persistir(new Almacen("Deposito Listado", "Calle Falsa", 10));
		Estacion estacion = persistir(new Estacion("Estacion Listado", "Av. Siempreviva", -34.6, -58.4, 5));
		Anclaje dock1 = persistir(new Anclaje(estacion, 1));
		Anclaje dock2 = persistir(new Anclaje(estacion, 2));
		Bicicleta alfa = persistir(new Bicicleta("LIST-ALFA", almacen));
		Bicicleta beta = persistir(new Bicicleta("LIST-BETA", almacen));
		Membresia mensual = persistir(new Membresia("Plan Listado Mensual", TipoMembresia.INDIVIDUAL, 30,
				new BigDecimal("1000"), new BigDecimal("10"), 5, 0));
		Membresia anual = persistir(new Membresia("Plan Listado Anual", TipoMembresia.INDIVIDUAL, 30,
				new BigDecimal("9000"), new BigDecimal("10"), 5, 0));
		planDeAna = persistir(new SuscripcionUsuario(ana, mensual, base.minus(Duration.ofDays(10)), base.plus(Duration.ofDays(20))));
		planDeBeto = new SuscripcionUsuario(beto, anual, base.minus(Duration.ofDays(400)), base.minus(Duration.ofDays(1)));
		planDeBeto.vencer();
		persistir(planDeBeto);

		enCurso = viaje(ana, alfa, dock1, planDeAna, base.minus(Duration.ofMinutes(10)), null, null);
		excedido = viaje(beto, beta, dock1, planDeBeto, base.minus(Duration.ofDays(2)), dock2, Duration.ofMinutes(60));
		corto = viaje(ana, beta, dock1, planDeAna, base.minus(Duration.ofDays(5)), dock2, Duration.ofMinutes(20));
		em.flush();
	}

	// ------------------------------------------------------------------ viajes

	@Test
	void filtraPorEnCursoOCerradosYOrdenaDelMasNuevoAlMasViejo() {
		assertThat(viajes(true, null, "listado", null, null)).containsExactly(enCurso.getId());
		assertThat(viajes(false, null, "listado", null, null)).containsExactly(excedido.getId(), corto.getId());
		assertThat(viajes(null, null, "listado", null, null))
				.containsExactly(enCurso.getId(), excedido.getId(), corto.getId());
	}

	@Test
	void excedioTrueTraeSoloLosQueSePasaronYFalseNoFiltra() {
		assertThat(viajes(null, true, "listado", null, null)).containsExactly(excedido.getId());
		assertThat(viajes(null, false, "listado", null, null)).hasSize(3);
	}

	@Test
	void desdeIncluyeElBordeYHastaLoExcluye() {
		Instant inicioExcedido = excedido.getFechaInicio();

		assertThat(viajes(null, null, "listado", inicioExcedido, null)).containsExactly(enCurso.getId(), excedido.getId());
		assertThat(viajes(null, null, "listado", null, inicioExcedido)).containsExactly(corto.getId());
		assertThat(viajes(null, null, "listado", corto.getFechaInicio(), enCurso.getFechaInicio()))
				.containsExactly(excedido.getId(), corto.getId());
	}

	@Test
	void buscaPorEmailOPorCodigoDeBiciSinImportarMayusculasNiEspacios() {
		assertThat(viajes(null, null, "BETO.LISTADO@EJEMPLO.COM", null, null)).containsExactly(excedido.getId());
		assertThat(viajes(null, null, "alfa", null, null)).containsExactly(enCurso.getId());
		assertThat(viajes(null, null, "  list-beta  ", null, null)).containsExactly(excedido.getId(), corto.getId());
		assertThat(viajes(null, null, "nadie-tiene-esto", null, null)).isEmpty();
	}

	@Test
	void unNumeroBuscaTambienPorElIdDelViaje() {
		assertThat(viajes(null, null, String.valueOf(corto.getId()), null, null)).containsExactly(corto.getId());
	}

	@Test
	void unTextoEnBlancoNoFiltra() {
		assertThat(viajes(null, null, "   ", null, null)).contains(enCurso.getId(), excedido.getId(), corto.getId());
	}

	@Test
	void paginaYCuentaElTotalSinTraerTodo() {
		Page<ViajeAdminResponse> primera = service.viajes(null, null, "listado", null, null, 0, 2);
		Page<ViajeAdminResponse> segunda = service.viajes(null, null, "listado", null, null, 1, 2);

		assertThat(primera.getContent()).extracting(ViajeAdminResponse::id).containsExactly(enCurso.getId(), excedido.getId());
		assertThat(primera.getTotalElements()).isEqualTo(3);
		assertThat(primera.getTotalPages()).isEqualTo(2);
		assertThat(segunda.getContent()).extracting(ViajeAdminResponse::id).containsExactly(corto.getId());
	}

	@Test
	void laFilaTraeElDockDeDestinoYSiSePaso() {
		ViajeAdminResponse fila = service.viajes(null, true, "listado", null, null, 0, 25).getContent().get(0);

		assertThat(fila.usuarioEmail()).isEqualTo("beto.listado@ejemplo.com");
		assertThat(fila.bicicletaCodigo()).isEqualTo("LIST-BETA");
		assertThat(fila.origen()).isEqualTo("Estacion Listado · dock 1");
		assertThat(fila.destino()).isEqualTo("Estacion Listado · dock 2");
		assertThat(fila.plan()).isEqualTo("Plan Listado Anual");
		assertThat(fila.duracionMinutos()).isEqualTo(60);
		assertThat(fila.excedioTiempo()).isTrue();
	}

	// ------------------------------------------------------------------ suscripciones

	@Test
	void filtraSuscripcionesPorEstado() {
		assertThat(suscripciones(EstadoSuscripcion.ACTIVA, "listado")).containsExactly(planDeAna.getId());
		assertThat(suscripciones(EstadoSuscripcion.VENCIDA, "listado")).containsExactly(planDeBeto.getId());
		assertThat(suscripciones(EstadoSuscripcion.CANCELADA, "listado")).isEmpty();
		assertThat(suscripciones(null, "listado")).containsExactly(planDeAna.getId(), planDeBeto.getId());
	}

	@Test
	void buscaSuscripcionesPorEmailOPorNombreDelPlan() {
		assertThat(suscripciones(null, "  ANUAL ")).containsExactly(planDeBeto.getId());
		assertThat(suscripciones(null, "ana.listado")).containsExactly(planDeAna.getId());
	}

	@Test
	void paginaLasSuscripcionesYCuentaElTotal() {
		Page<SuscripcionAdminResponse> primera = service.suscripciones(null, "listado", 0, 1);

		assertThat(primera.getContent()).extracting(SuscripcionAdminResponse::id).containsExactly(planDeAna.getId());
		assertThat(primera.getTotalElements()).isEqualTo(2);
	}

	@Test
	void laFilaDeSuscripcionDiceSiEstaVigente() {
		List<SuscripcionAdminResponse> filas = service.suscripciones(null, "listado", 0, 25).getContent();

		assertThat(filas).extracting(SuscripcionAdminResponse::vigente).containsExactly(true, false);
		assertThat(filas).extracting(SuscripcionAdminResponse::plan).containsExactly("Plan Listado Mensual", "Plan Listado Anual");
	}

	// ------------------------------------------------------------------ helpers

	private List<Long> viajes(Boolean enCurso, Boolean excedio, String q, Instant desde, Instant hasta) {
		return service.viajes(enCurso, excedio, q, desde, hasta, 0, 50).map(ViajeAdminResponse::id).getContent();
	}

	private List<Long> suscripciones(EstadoSuscripcion estado, String q) {
		return service.suscripciones(estado, q, 0, 50).map(SuscripcionAdminResponse::id).getContent();
	}

	private Viaje viaje(Usuario usuario, Bicicleta bici, Anclaje origen, SuscripcionUsuario plan, Instant inicio,
			Anclaje destino, Duration duracion) {
		Viaje viaje = new Viaje(usuario, bici, origen, plan);
		ReflectionTestUtils.setField(viaje, "fechaInicio", inicio);
		if (duracion != null) {
			viaje.cerrar(destino, inicio.plus(duracion), false);
		}
		return persistir(viaje);
	}

	private <T> T persistir(T entidad) {
		em.persist(entidad);
		return entidad;
	}
}

package com.mediconecta.modulos.tickets.service;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.tickets.dto.TicketResponse;
import com.mediconecta.modulos.tickets.entity.CategoriaTicket;
import com.mediconecta.modulos.tickets.entity.Ticket;
import com.mediconecta.modulos.tickets.repository.TicketRepository;
import com.mediconecta.modulos.usuario.entity.Rol;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;

/**
 * D-27: dos admins toman el mismo ticket en el mismo instante (HU-13.6, CP-103). Los dos leian
 * ABIERTO antes de que el otro guardara, y los dos recibian 200 aunque el ticket quedaba asignado
 * a uno solo.
 *
 * Una carrera no se ve con mocks: va contra una base y con dos transacciones de verdad. Para que
 * no dependa de la suerte, la transaccion del admin A queda abierta (sin commit) hasta que B
 * termina; si B esta esperando el bloqueo de A, no termina, y A sigue a los 1,5 segundos.
 *
 * Base propia, con un tiempo de espera de bloqueo mas largo que esos 1,5 s (el de H2 es 1 s).
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:tickets-concurrencia;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000")
@ActiveProfiles("h2")
class TomarTicketConcurrenteTest {

	@Autowired
	private TicketService tickets;
	@Autowired
	private TicketRepository ticketRepository;
	@Autowired
	private UsuarioRepository usuarios;
	@Autowired
	private PlatformTransactionManager transacciones;

	@Test
	void siDosAdminsLoTomanALaVezUnoRecibe200YElOtro409() throws Exception {
		Usuario cliente = usuarios.save(usuario(Rol.CLIENTE));
		Usuario adminA = usuarios.save(usuario(Rol.ADMIN));
		Usuario adminB = usuarios.save(usuario(Rol.ADMIN));
		Long ticketId = ticketRepository.save(new Ticket(cliente, null, CategoriaTicket.ANCLAJE, "no ancla")).getId();

		CountDownLatch aLoTomo = new CountDownLatch(1);
		CountDownLatch bTermino = new CountDownLatch(1);
		ExecutorService hilos = Executors.newFixedThreadPool(2);
		try {
			Future<Integer> a = hilos.submit(() -> new TransactionTemplate(transacciones).execute(estado -> {
				int codigo = tomar(adminA, ticketId);
				aLoTomo.countDown();
				esperar(bTermino, 1500);
				return codigo;
			}));
			Future<Integer> b = hilos.submit(() -> {
				esperar(aLoTomo, 10_000);
				try {
					return tomar(adminB, ticketId);
				} finally {
					bTermino.countDown();
				}
			});

			assertThat(List.of(a.get(20, SECONDS), b.get(20, SECONDS))).as("respuestas de A y de B")
					.containsExactly(200, 409);
		} finally {
			hilos.shutdownNow();
		}

		assertThat(tickets.listarAsignados(adminA.getId(), null)).extracting(TicketResponse::id).containsExactly(ticketId);
		assertThat(tickets.listarAsignados(adminB.getId(), null)).isEmpty();
	}

	private int tomar(Usuario admin, Long ticketId) {
		try {
			tickets.tomar(admin.getId(), ticketId);
			return 200;
		} catch (ResponseStatusException e) {
			return e.getStatusCode().value();
		}
	}

	private static void esperar(CountDownLatch senal, long milisegundos) {
		try {
			senal.await(milisegundos, MILLISECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private static Usuario usuario(Rol rol) {
		String unico = UUID.randomUUID().toString().substring(0, 8);
		return new Usuario("Prueba", rol.name(), unico + "@ejemplo.com", "hash", unico, "111", rol);
	}
}

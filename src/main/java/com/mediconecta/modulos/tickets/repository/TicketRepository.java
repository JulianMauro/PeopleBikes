package com.mediconecta.modulos.tickets.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mediconecta.modulos.tickets.entity.EstadoTicket;
import com.mediconecta.modulos.tickets.entity.Ticket;

import jakarta.persistence.LockModeType;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

	List<Ticket> findByUsuarioIdOrderByFechaCreacionDesc(Long usuarioId);

	/** Cola de trabajo del admin: los que todavia no tomo nadie. */
	List<Ticket> findByEstadoOrderByFechaCreacionAsc(EstadoTicket estado);

	List<Ticket> findByAdminIdOrderByFechaCreacionDesc(Long adminId);

	/**
	 * Lee el ticket bloqueando la fila (SELECT ... FOR UPDATE) hasta el fin de la transaccion.
	 * Lo usa tomar(): si dos admins lo toman a la vez, el segundo espera a que el primero
	 * termine y ya lo ve tomado. Sin el bloqueo los dos leian ABIERTO y los dos recibian 200 (D-27).
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select t from Ticket t where t.id = :id")
	Optional<Ticket> findByIdParaActualizar(@Param("id") Long id);
}

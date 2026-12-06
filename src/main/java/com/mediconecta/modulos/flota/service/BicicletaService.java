package com.mediconecta.modulos.flota.service;

import java.util.List;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.almacen.entity.Almacen;
import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;
import com.mediconecta.modulos.almacen.repository.AlmacenRepository;
import com.mediconecta.modulos.flota.dto.BicicletaRequest;
import com.mediconecta.modulos.flota.dto.BicicletaResponse;
import com.mediconecta.modulos.flota.entity.Bicicleta;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.mantenimiento.entity.EstadoOrden;
import com.mediconecta.modulos.mantenimiento.repository.OrdenReparacionRepository;


@Service
public class BicicletaService {

	/** Estados que un admin puede asignar a mano mientras la bici esta en un almacen. */
	private static final Set<EstadoBicicleta> ESTADOS_EDITABLES_EN_ALMACEN =
			Set.of(EstadoBicicleta.EN_REPARACION, EstadoBicicleta.DESACTIVADA);

	private final BicicletaRepository bicicletaRepository;
	private final AlmacenRepository almacenRepository;
	private final ViajeRepository viajeRepository;
	private final AuditoriaService auditoriaService;
	private final OrdenReparacionRepository ordenRepository;

	public BicicletaService(BicicletaRepository bicicletaRepository, AlmacenRepository almacenRepository,
			ViajeRepository viajeRepository, AuditoriaService auditoriaService,
			OrdenReparacionRepository ordenRepository) {
		this.ordenRepository = ordenRepository;
		this.bicicletaRepository = bicicletaRepository;
		this.almacenRepository = almacenRepository;
		this.viajeRepository = viajeRepository;
		this.auditoriaService = auditoriaService;
	}

	/** Cambia el codigo grabado en la bici. Tiene que seguir siendo unico. */
	@Transactional
	public BicicletaResponse renombrar(Long adminId, Long id, String codigoNuevo) {
		Bicicleta bicicleta = buscar(id);
		String nuevo = codigoNuevo.trim();
		if (!nuevo.equals(bicicleta.getCodigo()) && bicicletaRepository.existsByCodigo(nuevo)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "ya existe una bicicleta con ese codigo");
		}
		String anterior = bicicleta.getCodigo();
		bicicleta.renombrar(nuevo);
		auditoriaService.registrar(adminId, "RENOMBRAR_BICICLETA", "BICICLETA", id, anterior + " pasa a " + nuevo);
		return BicicletaResponse.desde(bicicleta);
	}

	/** Solo se da de baja una bici cargada por error: en un almacen y sin ningun viaje ni movimiento. */
	@Transactional
	public void eliminar(Long adminId, Long id) {
		Bicicleta bicicleta = buscar(id);
		if (bicicleta.getAlmacen() == null || bicicleta.getEstado() == EstadoBicicleta.EN_VIAJE) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "la bicicleta tiene que estar en un almacen para borrarla");
		}
		if (viajeRepository.existsByBicicletaId(id)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"la bicicleta ya hizo viajes: no se borra, desactivala");
		}
		try {
			bicicletaRepository.delete(bicicleta);
			bicicletaRepository.flush();
		} catch (DataIntegrityViolationException e) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"la bicicleta tiene historial (movimientos u ordenes de reparacion): no se borra");
		}
		auditoriaService.registrar(adminId, "ELIMINAR_BICICLETA", "BICICLETA", id,
				"Bicicleta " + bicicleta.getCodigo() + " eliminada");
	}

	@Transactional
	public BicicletaResponse crear(BicicletaRequest request) {
		if (bicicletaRepository.existsByCodigo(request.codigo())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "ya existe una bicicleta con ese codigo");
		}

		Almacen almacen = almacenRepository.findById(request.almacenId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "almacen no encontrado"));

		if (bicicletaRepository.countByAlmacenId(almacen.getId()) >= almacen.getCapacidad()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"el almacen " + almacen.getNombre() + " esta lleno (" + almacen.getCapacidad() + " lugares)");
		}

		Bicicleta bicicleta = new Bicicleta(request.codigo(), almacen);
		return BicicletaResponse.desde(bicicletaRepository.save(bicicleta));
	}

	@Transactional(readOnly = true)
	public List<BicicletaResponse> listar() {
		return bicicletaRepository.findAll().stream()
				.map(BicicletaResponse::desde)
				.toList();
	}

	@Transactional(readOnly = true)
	public BicicletaResponse obtenerPorId(Long id) {
		return BicicletaResponse.desde(buscar(id));
	}

	/** Cambia el estado de una bici que ya esta en un almacen (ciclo de reparacion). */
	@Transactional
	public BicicletaResponse cambiarEstadoEnAlmacen(Long id, EstadoBicicleta nuevoEstado) {
		Bicicleta bicicleta = buscar(id);

		if (bicicleta.getAlmacen() == null) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"la bicicleta debe estar en un almacen para cambiar su estado");
		}
		// El pedido esta bien formado; lo que choca es la transicion desde el estado actual: 409, no 400.
		if (!ESTADOS_EDITABLES_EN_ALMACEN.contains(nuevoEstado)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "transicion invalida de " + bicicleta.getEstado()
					+ " a " + nuevoEstado + ": en un almacen solo se puede pasar a EN_REPARACION o DESACTIVADA");
		}

		// Si la reparacion tiene una orden abierta, la bici sale de EN_REPARACION cerrando la orden
		// (que registra resolucion y costo), no a mano: si no, la orden quedaba abierta para siempre.
		if (bicicleta.getEstado() == EstadoBicicleta.EN_REPARACION && nuevoEstado != EstadoBicicleta.EN_REPARACION
				&& ordenRepository.existsByBicicletaIdAndEstado(id, EstadoOrden.ABIERTA)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "la bicicleta " + bicicleta.getCodigo()
					+ " tiene una orden de reparacion abierta: cerrala en Mantenimiento");
		}

		bicicleta.moverAAlmacen(bicicleta.getAlmacen(), nuevoEstado);
		return BicicletaResponse.desde(bicicleta);
	}

	Bicicleta buscar(Long id) {
		return bicicletaRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "bicicleta no encontrada"));
	}
}

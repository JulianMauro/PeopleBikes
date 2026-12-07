package com.mediconecta.modulos.membresia.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.mediconecta.modulos.membresia.service.VencimientoSuscripcionService.Resultado;

/**
 * Dispara VencimientoSuscripcionService.procesar() cada hora.
 *
 * Esta en una clase aparte a proposito: asi la llamada pasa por el proxy de Spring y procesar()
 * corre dentro de su transaccion. Cuando el @Scheduled estaba en el mismo service, procesar() se
 * llamaba desde adentro de la clase, el @Transactional no se aplicaba y no se guardaba nada:
 * las suscripciones seguian ACTIVA y cada hora salian otra vez los mismos avisos (D-30).
 */
@Component
public class VencimientoSuscripcionJob {

	private static final Logger log = LoggerFactory.getLogger(VencimientoSuscripcionJob.class);

	private final VencimientoSuscripcionService vencimientos;

	public VencimientoSuscripcionJob(VencimientoSuscripcionService vencimientos) {
		this.vencimientos = vencimientos;
	}

	/** Cada hora, y una vez al minuto de arrancar la app (por si estuvo apagada y se acumularon vencimientos). */
	@Scheduled(initialDelay = 60_000, fixedDelay = 3_600_000)
	public void programado() {
		try {
			Resultado r = vencimientos.procesar();
			if (r.vencidas() > 0 || r.avisosPrevios() > 0) {
				log.info("vencimientos: {} suscripciones vencidas, {} avisos previos", r.vencidas(), r.avisosPrevios());
			}
		} catch (RuntimeException e) {
			log.error("fallo el job de vencimientos de suscripciones", e);
		}
	}
}

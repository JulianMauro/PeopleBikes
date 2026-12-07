import { useCallback, useEffect, useState } from 'react';
import { estacionesApi } from '../api/estaciones';
import type { AnclajeResponse, EstacionResponse } from '../types/dto';

export interface EstacionConDisponibilidad extends EstacionResponse {
	anclajes: AnclajeResponse[];
	/** Anclaje OCUPADO = hay una bici trabada ahi, lista para sacar. */
	bicisDisponibles: number;
	/** Anclaje LIBRE = hay lugar para devolver una bici. */
	anclajesLibres: number;
	fueraServicio: number;
}

function resumir(estacion: EstacionResponse, anclajes: AnclajeResponse[]): EstacionConDisponibilidad {
	return {
		...estacion,
		anclajes: [...anclajes].sort((a, b) => a.numero - b.numero),
		bicisDisponibles: anclajes.filter((a) => a.estado === 'OCUPADO').length,
		anclajesLibres: anclajes.filter((a) => a.estado === 'LIBRE').length,
		fueraServicio: anclajes.filter((a) => a.estado === 'FUERA_SERVICIO').length,
	};
}

/** Estaciones activas con el detalle de sus anclajes, para la pantalla publica de disponibilidad. */
/** Las estaciones activas con cuantas bicis y lugares libres tiene cada una. */
async function cargarEstaciones(): Promise<EstacionConDisponibilidad[]> {
	const lista = (await estacionesApi.listar()).filter((e) => e.activa);
	return Promise.all(lista.map(async (e) => resumir(e, await estacionesApi.listarAnclajes(e.id))));
}

export function useEstaciones() {
	const [estaciones, setEstaciones] = useState<EstacionConDisponibilidad[]>([]);
	const [cargando, setCargando] = useState(true);
	const [error, setError] = useState<string | null>(null);

	// Los cambios de estado van en los callbacks de la promesa, cuando llega la respuesta: llamarla
	// desde el efecto de abajo no dispara un render extra antes de tiempo (regla set-state-in-effect).
	const recargar = useCallback(
		() =>
			cargarEstaciones()
				.then((conAnclajes) => {
					setEstaciones(conAnclajes);
					setError(null);
				})
				.catch(() => setError('No se pudo cargar el estado de las estaciones.'))
				.finally(() => setCargando(false)),
		[],
	);

	useEffect(() => {
		void recargar();
	}, [recargar]);

	return { estaciones, cargando, error, recargar };
}

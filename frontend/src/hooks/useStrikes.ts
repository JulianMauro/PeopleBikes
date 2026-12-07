import { useCallback, useEffect, useState } from 'react';
import { strikesApi } from '../api/strikes';
import type { StrikeResponse } from '../types/dto';

/**
 * Strikes del usuario.
 * Vive en un hook para que "Mi cuenta" comparta los mismos datos entre la tabla de
 * strikes y el contador de notificaciones, y los recargue cuando se salda un pago.
 */
export function useStrikes() {
	const [strikes, setStrikes] = useState<StrikeResponse[]>([]);
	const [error, setError] = useState<string | null>(null);

	// No rechaza nunca: si falla, deja el mensaje (una tabla vacia pareceria "no tenes strikes").
	const recargar = useCallback(() => {
		return strikesApi
			.listarPropios()
			.then((lista) => {
				setStrikes(lista);
				setError(null);
			})
			.catch(() => setError('No se pudieron cargar tus strikes.'));
	}, []);

	useEffect(() => {
		void recargar();
	}, [recargar]);

	return { strikes, error, recargar };
}

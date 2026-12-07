import { useCallback, useEffect, useState } from 'react';
import { ApiError } from '../../api/client';
import type { Columna } from './comun';

/** Funciones y el hook de carga que comparten las pantallas del panel (los componentes están en comun.tsx). */

export function mensajeDe(err: unknown, porDefecto = 'algo salió mal'): string {
	return err instanceof ApiError ? err.message : porDefecto;
}

/** Carga un recurso al montar (y cuando cambian las dependencias) y deja recargarlo a mano. */
export function useCarga<T>(cargar: () => Promise<T>, dependencias: unknown[] = []) {
	const [datos, setDatos] = useState<T | null>(null);
	const [cargando, setCargando] = useState(true);
	const [error, setError] = useState<string | null>(null);

	// eslint-disable-next-line react-hooks/exhaustive-deps
	const memo = useCallback(cargar, dependencias);

	const recargar = useCallback(() => {
		setCargando(true);
		return memo()
			.then((d) => {
				setDatos(d);
				setError(null);
			})
			.catch((e) => setError(mensajeDe(e, 'no se pudo cargar')))
			.finally(() => setCargando(false));
	}, [memo]);

	useEffect(() => {
		void recargar();
	}, [recargar]);

	return { datos, cargando, error, recargar, setDatos };
}

/** Baja las filas visibles como CSV (con BOM para que Excel respete los acentos). */
export function exportarCsv<F>(nombre: string, columnas: Columna<F>[], filas: F[]) {
	const exportables = columnas.filter((c) => c.csv);
	const escapar = (v: unknown) => {
		const t = v === null || v === undefined ? '' : String(v);
		return /[",\n;]/.test(t) ? `"${t.replace(/"/g, '""')}"` : t;
	};
	const lineas = [
		exportables.map((c) => escapar(c.titulo)).join(';'),
		...filas.map((f) => exportables.map((c) => escapar(c.csv!(f))).join(';')),
	];
	const blob = new Blob(['﻿' + lineas.join('\r\n')], { type: 'text/csv;charset=utf-8' });
	const url = URL.createObjectURL(blob);
	const a = document.createElement('a');
	a.href = url;
	a.download = nombre;
	a.click();
	URL.revokeObjectURL(url);
}

export function fechaHora(iso: string | null | undefined): string {
	if (!iso) return '—';
	return new Date(iso).toLocaleString('es-AR', { dateStyle: 'short', timeStyle: 'short' });
}

export function pesos(valor: number | string | null | undefined): string {
	if (valor === null || valor === undefined) return '—';
	return `$ ${Number(valor).toLocaleString('es-AR', { minimumFractionDigits: 0, maximumFractionDigits: 2 })}`;
}

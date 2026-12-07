import type { ReactNode } from 'react';
import '../../styles/admin-extra.css';

/**
 * Piezas chicas que comparten las pantallas nuevas del panel (operación de flota, comercial,
 * pagos, auditoría...). Las secciones viejas tienen su propio markup; esto evita repetirlo
 * en cada pantalla nueva sin tocarlas.
 *
 * Este archivo solo exporta componentes y tipos: las funciones y el hook useCarga están en
 * utilidades.ts. Si un .tsx exporta otra cosa, Vite no puede recargar sus componentes en
 * caliente (regla only-export-components del lint).
 */

interface PestanasProps<T extends string> {
	actual: T;
	opciones: { id: T; etiqueta: string; contador?: number }[];
	onCambio: (id: T) => void;
}

export function Pestanas<T extends string>({ actual, opciones, onCambio }: PestanasProps<T>) {
	return (
		<div className="pestanas-admin" role="tablist">
			{opciones.map((o) => (
				<button
					key={o.id}
					role="tab"
					aria-selected={actual === o.id}
					className={actual === o.id ? 'boton-chico activo' : 'boton-chico'}
					onClick={() => onCambio(o.id)}
				>
					{o.etiqueta}
					{o.contador !== undefined && o.contador > 0 ? ` (${o.contador})` : ''}
				</button>
			))}
		</div>
	);
}

export interface Columna<F> {
	titulo: string;
	celda: (fila: F) => ReactNode;
	/** Para la exportación CSV: el valor plano de la celda. Sin esto la columna no se exporta. */
	csv?: (fila: F) => string | number | null | undefined;
}

interface TablaProps<F> {
	titulo: string;
	columnas: Columna<F>[];
	filas: F[];
	clave: (fila: F) => string | number;
	vacio?: string;
}

export function Tabla<F>({ titulo, columnas, filas, clave, vacio = 'No hay nada para mostrar.' }: TablaProps<F>) {
	return (
		<div className="tabla-scroll">
			<table className="tabla tabla-apilable">
				<caption>{titulo}</caption>
				<thead>
					<tr>
						{columnas.map((c) => (
							<th key={c.titulo} scope="col">
								{c.titulo}
							</th>
						))}
					</tr>
				</thead>
				<tbody>
					{filas.map((f) => (
						<tr key={clave(f)}>
							{columnas.map((c) => (
								<td key={c.titulo} data-label={c.titulo}>
									{c.celda(f)}
								</td>
							))}
						</tr>
					))}
					{filas.length === 0 && (
						<tr>
							<td colSpan={columnas.length} className="ayuda">
								{vacio}
							</td>
						</tr>
					)}
				</tbody>
			</table>
		</div>
	);
}

export function Estado({ cargando, error }: { cargando: boolean; error: string | null }) {
	if (cargando) return <p className="ayuda">Cargando…</p>;
	if (error) return <p className="error">{error}</p>;
	return null;
}

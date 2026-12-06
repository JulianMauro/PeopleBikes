import { randomBytes, randomUUID } from 'node:crypto';

/**
 * Generadores de datos unicos para cada corrida.
 *
 * Los escenarios corren igual sobre una base recien creada que sobre una que ya
 * tiene datos (de corridas anteriores o de uso manual): por eso nada se busca por
 * id fijo ni por nombre "conocido". Todo lo que un test necesita lo crea con un
 * sufijo propio y despues lo busca por ese sufijo.
 */

/** Sufijo corto y unico: milisegundos de la corrida + 4 hex al azar. */
export function sufijoUnico(): string {
	return `${Date.now()}-${randomBytes(2).toString('hex')}`;
}

/** Email con el formato acordado para los usuarios de prueba: e2e-<timestamp>-<rand>@test.com */
export function emailUnico(): string {
	return `e2e-${sufijoUnico()}@test.com`;
}

/** Password de prueba generada en cada corrida: no hay credenciales de clientes escritas en el repo. */
export function passwordDePrueba(): string {
	return `Pb-${randomUUID()}`;
}

export interface DatosCliente {
	nombre: string;
	apellido: string;
	email: string;
	password: string;
}

/** Datos de un cliente nuevo. El nombre lleva el sufijo para poder reconocerlo en la barra de navegacion. */
export function datosClienteNuevo(): DatosCliente {
	const sufijo = sufijoUnico();
	return {
		nombre: `Ana${sufijo.slice(-4)}`,
		apellido: `E2E ${sufijo}`,
		email: `e2e-${sufijo}@test.com`,
		password: passwordDePrueba(),
	};
}

/** Escapa un texto para usarlo literal dentro de una RegExp (los nombres llevan guiones y numeros). */
export function literal(texto: string): RegExp {
	return new RegExp(texto.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'));
}

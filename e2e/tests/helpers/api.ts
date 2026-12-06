import type { APIRequestContext } from '@playwright/test';
import { datosClienteNuevo, type DatosCliente } from './datos';

/**
 * Cliente minimo de la API REST para PREPARAR datos de los escenarios (y verificar
 * el resultado del lado del servidor). Lo que el escenario quiere probar se hace
 * siempre por la UI; esto solo arma el terreno: estaciones, anclajes, bicis,
 * planes y usuarios, con el token del admin o del cliente segun corresponda.
 *
 * Endpoints tomados de la especificacion OpenAPI (GET /api/docs).
 */

/** Credenciales del admin por defecto de docker-compose (ADMIN_EMAIL / ADMIN_PASSWORD). */
export const ADMIN = {
	email: process.env.E2E_ADMIN_EMAIL ?? 'admin@mediconecta.com',
	password: process.env.E2E_ADMIN_PASSWORD ?? 'admin1234',
};

// ---- DTOs (solo los campos que usan los tests) ----

export interface Usuario {
	id: number;
	nombre: string;
	apellido: string;
	email: string;
	rol: string;
}

interface AuthResponse {
	accessToken: string;
	usuario: Usuario;
}

export interface Almacen {
	id: number;
	nombre: string;
}

export interface Estacion {
	id: number;
	nombre: string;
	direccion: string;
	capacidad: number;
	activa: boolean;
}

export interface Anclaje {
	id: number;
	estacionId: number;
	numero: number;
	estado: 'LIBRE' | 'OCUPADO' | 'FUERA_SERVICIO';
}

export interface Bicicleta {
	id: number;
	codigo: string;
	estado: 'DISPONIBLE' | 'EN_VIAJE' | 'DESACTIVADA' | 'EN_REPARACION';
	anclajeId: number | null;
	almacenId: number | null;
}

export interface Membresia {
	id: number;
	nombre: string;
	precio: number;
	tiempoPermitidoMinutos: number;
	activa: boolean;
}

export interface Pago {
	id: number;
	membresiaId: number | null;
	concepto: 'MEMBRESIA' | 'TIEMPO_EXTRA';
	monto: number;
	estado: 'PENDIENTE' | 'PAGADO' | 'RECHAZADO' | 'ANULADO' | 'REEMBOLSADO';
	referenciaPasarela: string | null;
}

export interface Suscripcion {
	id: number;
	membresiaId: number;
	estado: 'ACTIVA' | 'VENCIDA' | 'CANCELADA';
}

export interface Viaje {
	id: number;
	codigoBicicleta: string;
	anclajeOrigenId: number;
	anclajeDestinoId: number | null;
	fechaFin: string | null;
	excedioTiempo: boolean;
}

export interface Ticket {
	id: number;
	usuarioId: number;
	adminId: number | null;
	motivo: string;
	estado: 'ABIERTO' | 'EN_CHAT' | 'RESUELTO';
}

// ---- Llamada generica ----

type Metodo = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';

/**
 * Hace la llamada y, si no es 2xx, corta con un error legible: los errores de la
 * API vienen como Problem Details (RFC 9457) y el "detail" dice que salio mal.
 */
async function llamar<T>(
	request: APIRequestContext,
	metodo: Metodo,
	ruta: string,
	{ token, body }: { token?: string; body?: unknown } = {},
): Promise<T> {
	const res = await request.fetch(ruta, {
		method: metodo,
		headers: token ? { Authorization: `Bearer ${token}` } : undefined,
		data: body,
	});
	const texto = await res.text();
	if (!res.ok()) {
		let detalle = texto;
		try {
			const problema = JSON.parse(texto) as { title?: string; detail?: string };
			detalle = `${problema.title ?? ''}: ${problema.detail ?? texto}`;
		} catch {
			// cuerpo no JSON: queda el texto tal cual
		}
		throw new Error(`${metodo} ${ruta} respondio ${res.status()} — ${detalle}`);
	}
	return (texto ? JSON.parse(texto) : undefined) as T;
}

async function iniciarSesionApi(request: APIRequestContext, email: string, password: string): Promise<AuthResponse> {
	// Solo con credenciales correctas: el login tiene limite de 5 fallos por IP (429).
	return llamar<AuthResponse>(request, 'POST', '/api/auth/login', { body: { email, password } });
}

// ---- Admin ----

/** Operaciones de alta que hace el admin para preparar cada escenario. */
export class AdminApi {
	private readonly pendientes: { descripcion: string; tarea: () => Promise<unknown> }[] = [];

	private constructor(
		private readonly request: APIRequestContext,
		private readonly token: string,
		readonly usuario: Usuario,
	) {}

	static async conectar(request: APIRequestContext): Promise<AdminApi> {
		const auth = await iniciarSesionApi(request, ADMIN.email, ADMIN.password);
		return new AdminApi(request, auth.accessToken, auth.usuario);
	}

	private llamar<T>(metodo: Metodo, ruta: string, body?: unknown): Promise<T> {
		return llamar<T>(this.request, metodo, ruta, { token: this.token, body });
	}

	/** Anota una limpieza para cuando termine el test (la ejecuta el fixture adminApi). */
	alTerminar(descripcion: string, tarea: () => Promise<unknown>): void {
		this.pendientes.push({ descripcion, tarea });
	}

	/**
	 * Limpieza best-effort: da de baja (logica) lo que el test dio de alta para que
	 * la base no se llene de planes y estaciones de prueba. Corre pase o falle el
	 * test, en orden inverso al alta, y nunca decide el resultado del escenario.
	 */
	async limpiar(): Promise<void> {
		for (const { descripcion, tarea } of this.pendientes.splice(0).reverse()) {
			try {
				await tarea();
			} catch (error) {
				console.warn(`[limpieza] no se pudo ${descripcion}: ${(error as Error).message}`);
			}
		}
	}

	crearAlmacen(nombre: string): Promise<Almacen> {
		return this.llamar('POST', '/api/almacenes', { nombre, direccion: 'Depósito E2E', capacidad: 50 });
	}

	crearEstacion(datos: { nombre: string; direccion: string; capacidad: number }): Promise<Estacion> {
		return this.llamar('POST', '/api/estaciones', datos);
	}

	listarEstaciones(): Promise<Estacion[]> {
		return this.llamar('GET', '/api/estaciones');
	}

	desactivarEstacion(id: number): Promise<void> {
		return this.llamar('DELETE', `/api/estaciones/${id}`);
	}

	agregarAnclaje(estacionId: number, numero: number): Promise<Anclaje> {
		return this.llamar('POST', `/api/estaciones/${estacionId}/anclajes`, { numero });
	}

	listarAnclajes(estacionId: number): Promise<Anclaje[]> {
		return this.llamar('GET', `/api/estaciones/${estacionId}/anclajes`);
	}

	/** Toda bici nueva entra a la flota por un almacen (queda DESACTIVADA hasta desplegarla). */
	crearBicicleta(codigo: string, almacenId: number): Promise<Bicicleta> {
		return this.llamar('POST', '/api/bicicletas', { codigo, almacenId });
	}

	obtenerBicicleta(id: number): Promise<Bicicleta> {
		return this.llamar('GET', `/api/bicicletas/${id}`);
	}

	/** Traslado almacen -> estacion: la bici queda DISPONIBLE en el primer anclaje libre. */
	desplegarBicis(almacenId: number, estacionId: number, bicicletaIds: number[]): Promise<unknown> {
		return this.llamar('POST', '/api/movimientos-bicis', {
			origenAlmacenId: almacenId,
			destinoEstacionId: estacionId,
			bicicletaIds,
		});
	}

	crearMembresia(datos: {
		nombre: string;
		precio: number;
		tiempoPermitidoMinutos?: number;
		viajesPorDia?: number;
	}): Promise<Membresia> {
		return this.llamar('POST', '/api/membresias', {
			tipo: 'MENSUAL',
			tiempoPermitidoMinutos: 30,
			viajesPorDia: 10,
			// Sin espera entre viajes: el escenario no depende del reloj.
			tiempoEsperaMinutos: 0,
			tarifaMinutoExtra: 10,
			descripcion: 'Plan creado por los tests E2E',
			promocional: false,
			...datos,
		});
	}

	/** Baja logica: el plan deja de ofrecerse pero las suscripciones existentes se conservan. */
	desactivarMembresia(id: number): Promise<void> {
		return this.llamar('DELETE', `/api/membresias/${id}`);
	}

	resolverTicket(id: number): Promise<Ticket> {
		return this.llamar('PATCH', `/api/tickets/${id}/resolver`);
	}
}

// ---- Cliente ----

/** Un cliente registrado por la API, con su token para verificar el estado del lado del servidor. */
export class ClienteApi {
	private constructor(
		private readonly request: APIRequestContext,
		private readonly token: string,
		readonly usuario: Usuario,
		readonly credenciales: DatosCliente,
	) {}

	/** Alta por el endpoint publico de registro: siempre crea rol CLIENTE. */
	static async registrar(request: APIRequestContext, datos: DatosCliente = datosClienteNuevo()): Promise<ClienteApi> {
		const auth = await llamar<AuthResponse>(request, 'POST', '/api/auth/register', { body: datos });
		return new ClienteApi(request, auth.accessToken, auth.usuario, datos);
	}

	private llamar<T>(metodo: Metodo, ruta: string, body?: unknown): Promise<T> {
		return llamar<T>(this.request, metodo, ruta, { token: this.token, body });
	}

	/** Contratar genera un pago PENDIENTE; el plan se activa recien al confirmarlo. */
	contratar(membresiaId: number): Promise<Pago> {
		return this.llamar('POST', '/api/suscripciones', { membresiaId });
	}

	/** Lo mismo que hace el boton "Pagar" en modo simulado (sin Mercado Pago). */
	confirmarPago(pagoId: number): Promise<Pago> {
		return this.llamar('POST', `/api/pagos/${pagoId}/confirmar`, { referenciaPasarela: `SIM-E2E-${Date.now()}` });
	}

	/** Atajo para los escenarios que necesitan un cliente que YA tiene un plan activo. */
	async contratarYPagar(membresiaId: number): Promise<Pago> {
		const pago = await this.contratar(membresiaId);
		return this.confirmarPago(pago.id);
	}

	suscripciones(): Promise<Suscripcion[]> {
		return this.llamar('GET', '/api/suscripciones');
	}

	pagos(): Promise<Pago[]> {
		return this.llamar('GET', '/api/pagos');
	}

	viajes(): Promise<Viaje[]> {
		return this.llamar('GET', '/api/viajes');
	}

	tickets(): Promise<Ticket[]> {
		return this.llamar('GET', '/api/tickets');
	}

	me(): Promise<Usuario> {
		return this.llamar('GET', '/api/auth/me');
	}
}

/** GET /api/auth/me con un token cualquiera (por ejemplo, el que guardo el navegador). */
export function usuarioDelToken(request: APIRequestContext, token: string): Promise<Usuario> {
	return llamar<Usuario>(request, 'GET', '/api/auth/me', { token });
}

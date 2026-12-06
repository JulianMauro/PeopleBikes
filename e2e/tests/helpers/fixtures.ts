import { test as base, type Page } from '@playwright/test';
import { AdminApi, ClienteApi, type Anclaje, type Bicicleta, type Estacion, type Membresia } from './api';
import { sufijoUnico } from './datos';

/**
 * Fixtures compartidos por los escenarios.
 *
 * Cada fixture crea por la API, con el token del admin, exactamente lo que su
 * escenario necesita, con nombres unicos de esta corrida. Nada depende de ids
 * fijos ni de datos sembrados a mano: los tests pasan igual con la base vacia
 * que deja un "docker compose up" en CI y con una base que ya tiene datos.
 */

/** Todo lo que necesita el escenario de sacar y devolver una bici. */
export interface EscenarioViaje {
	/** Cliente con un plan ya contratado y pagado (precondicion del escenario). */
	cliente: ClienteApi;
	plan: Membresia;
	bici: Bicicleta;
	/** Estacion donde esta anclada la bici. */
	origen: Estacion;
	anclajeOrigen: Anclaje;
	/** Estacion distinta, con un unico anclaje libre, donde se devuelve. */
	destino: Estacion;
	anclajeDestino: Anclaje;
}

interface Fixtures {
	/** API con el token del admin. Al terminar el test ejecuta las limpiezas anotadas con alTerminar(). */
	adminApi: AdminApi;
	/** Cliente recien registrado por la API, sin plan. */
	cliente: ClienteApi;
	escenarioViaje: EscenarioViaje;
	/** Pagina en un contexto de navegador aparte (otra sesion, como otra persona en otra PC). Arranca sin login. */
	paginaAdmin: Page;
}

export const test = base.extend<Fixtures>({
	adminApi: async ({ request }, use) => {
		const api = await AdminApi.conectar(request);
		await use(api);
		// Depende de "request": corre antes de que se cierre ese contexto HTTP.
		await api.limpiar();
	},

	cliente: async ({ request }, use) => {
		await use(await ClienteApi.registrar(request));
	},

	escenarioViaje: async ({ request, adminApi }, use) => {
		const s = sufijoUnico();

		// Infraestructura: una bici nueva en un almacen, desplegada a la estacion de origen.
		const almacen = await adminApi.crearAlmacen(`E2E Depósito ${s}`);
		const origen = await adminApi.crearEstacion({ nombre: `E2E Origen ${s}`, direccion: 'Av. Corrientes 1000', capacidad: 2 });
		adminApi.alTerminar('desactivar la estacion de origen', () => adminApi.desactivarEstacion(origen.id));
		const anclajeOrigen = await adminApi.agregarAnclaje(origen.id, 1);

		const destino = await adminApi.crearEstacion({ nombre: `E2E Destino ${s}`, direccion: 'Av. Santa Fe 2000', capacidad: 2 });
		adminApi.alTerminar('desactivar la estacion de destino', () => adminApi.desactivarEstacion(destino.id));
		const anclajeDestino = await adminApi.agregarAnclaje(destino.id, 1);

		const biciCreada = await adminApi.crearBicicleta(`E2E-${s}`, almacen.id);
		await adminApi.desplegarBicis(almacen.id, origen.id, [biciCreada.id]);
		const bici = await adminApi.obtenerBicicleta(biciCreada.id);

		// Plan propio con margen de tiempo: el viaje del test dura segundos y no puede excederse.
		const plan = await adminApi.crearMembresia({ nombre: `E2E Plan Viaje ${s}`, precio: 1000, tiempoPermitidoMinutos: 30 });
		adminApi.alTerminar('desactivar el plan del viaje', () => adminApi.desactivarMembresia(plan.id));

		// Cliente con el plan contratado y pagado: es la precondicion, no lo que se prueba aca.
		const cliente = await ClienteApi.registrar(request);
		await cliente.contratarYPagar(plan.id);

		await use({ cliente, plan, bici, origen, anclajeOrigen, destino, anclajeDestino });
	},

	paginaAdmin: async ({ browser }, use) => {
		// Playwright le aplica a este contexto las mismas opciones "use" del config (baseURL, reducedMotion...).
		const contexto = await browser.newContext();
		const pagina = await contexto.newPage();
		await use(pagina);
		await contexto.close();
	},
});

export { expect } from '@playwright/test';

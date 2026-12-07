import { chromium, type BrowserContext } from '@playwright/test';
import { existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { test, expect } from '../tests/helpers/fixtures';
import { ADMIN } from '../tests/helpers/api';
import { iniciarSesion } from '../tests/helpers/ui';

/**
 * Lighthouse sobre las mismas pantallas que el chequeo responsive, con sesion iniciada.
 *
 * Lighthouse abre cada pagina en una pestaña nueva del navegador al que se conecta. Para que
 * esa pestaña tenga la sesion, el navegador es un contexto persistente (la pestaña nueva cae en
 * el mismo perfil y ve el token del localStorage) con el puerto de depuracion abierto, y
 * Lighthouse corre con disableStorageReset para no borrarlo antes de cargar.
 *
 * El minimo es 90 en accesibilidad. Rendimiento, buenas practicas y SEO se registran: el de
 * rendimiento depende de la maquina y de la red simulada, no solo de la app.
 */
const BASE = process.env.E2E_BASE_URL ?? 'http://localhost';
const PUERTO = 9223;
const MINIMO_ACCESIBILIDAD = 90;
const CATEGORIAS = ['performance', 'accessibility', 'best-practices', 'seo'] as const;
const NOMBRES: Record<(typeof CATEGORIAS)[number], string> = {
	performance: 'Rendimiento',
	accessibility: 'Accesibilidad',
	'best-practices': 'Buenas prácticas',
	seo: 'SEO',
};

const PUBLICAS = ['/login', '/register'];
const CLIENTE = ['/', '/estaciones', '/mapa', '/planes', '/tickets', '/cuenta'];
const PANEL = ['/admin', '/admin/estaciones', '/admin/flota', '/admin/movimientos', '/admin/pagos', '/admin/usuarios', '/admin/reportes/operacion'];
const FORMATOS = ['celular', 'escritorio'] as const;

const RESUMEN = path.resolve(__dirname, '../../docs/testing/evidencias/lighthouse');
const INFORMES = path.resolve(__dirname, '../test-results/lighthouse');

interface Resultado {
	grupo: string;
	ruta: string;
	formato: (typeof FORMATOS)[number];
	puntajes: Record<string, number | null>;
	/** Auditorias con peso que no pasaron, por categoria: "id: titulo". */
	fallas: Record<string, string[]>;
}

const GRUPOS = ['publica', 'cliente', 'panel'];

async function navegadorConDepuracion(): Promise<{ contexto: BrowserContext; cerrar: () => Promise<void> }> {
	const perfil = mkdtempSync(path.join(tmpdir(), 'lighthouse-'));
	const contexto = await chromium.launchPersistentContext(perfil, {
		// El Chromium completo (headless nuevo), no el headless-shell: es el que mide Lighthouse.
		channel: 'chromium',
		baseURL: BASE,
		locale: 'es-AR',
		args: [`--remote-debugging-port=${PUERTO}`],
	});
	return {
		contexto,
		cerrar: async () => {
			await contexto.close();
			rmSync(perfil, { recursive: true, force: true });
		},
	};
}

/** Para repetir solo algunas pantallas: LIGHTHOUSE_RUTAS=/admin/pagos,/planes */
const SOLO = process.env.LIGHTHOUSE_RUTAS?.split(',');

async function auditar(grupo: string, todas: string[]): Promise<void> {
	const rutas = SOLO ? todas.filter((r) => SOLO.includes(r)) : todas;
	const { default: lighthouse } = await import('lighthouse');
	const { default: configEscritorio } = await import('lighthouse/core/config/desktop-config.js');
	mkdirSync(INFORMES, { recursive: true });
	const resultados: Resultado[] = [];

	// Cada grupo deja sus resultados en un archivo y rehace el resumen con los que haya: si un
	// test falla, Playwright reinicia el worker y lo que estuviera en memoria se perderia.
	try {
		for (const ruta of rutas) {
			for (const formato of FORMATOS) {
				const corrida = await lighthouse(
					BASE + ruta,
					{
						port: PUERTO,
						hostname: '127.0.0.1',
						output: 'html',
						logLevel: 'error',
						disableStorageReset: true,
						onlyCategories: [...CATEGORIAS],
					},
					formato === 'escritorio' ? configEscritorio : undefined,
				);
				if (!corrida) throw new Error(`Lighthouse no devolvio resultado para ${ruta}`);
				const { lhr } = corrida;

				// Si la sesion no llego a la pestaña de Lighthouse, la app redirige al login y se
				// estaria midiendo otra pantalla.
				expect(new URL(lhr.finalDisplayedUrl).pathname, `${ruta} terminó en otra página`).toBe(ruta);

				const puntajes: Record<string, number | null> = {};
				const fallas: Record<string, string[]> = {};
				for (const categoria of CATEGORIAS) {
					const c = lhr.categories[categoria];
					puntajes[categoria] = c.score === null ? null : Math.round(c.score * 100);
					fallas[categoria] = c.auditRefs
						.filter((ref) => ref.weight > 0)
						.map((ref) => lhr.audits[ref.id])
						.filter((a) => a.score !== null && a.score < 1)
						.map((a) => `${a.id}: ${a.title}`);
				}
				resultados.push({ grupo, ruta, formato, puntajes, fallas });

				const pantalla = ruta === '/' ? 'inicio' : ruta.slice(1).replaceAll('/', '-');
				writeFileSync(path.join(INFORMES, `${grupo}-${pantalla}-${formato}.html`), corrida.report as string);

				expect
					.soft(puntajes.accessibility, `accesibilidad de ${ruta} (${formato}): ${fallas.accessibility.join(' | ')}`)
					.toBeGreaterThanOrEqual(MINIMO_ACCESIBILIDAD);

				// Mas estricto que el minimo: ninguna auditoria de accesibilidad fallada. Antes fallaban
				// el contraste de la leyenda de los graficos del panel (D-32) y el orden de los titulos
				// de /planes en el celular.
				expect.soft(fallas.accessibility, `auditorías de accesibilidad falladas en ${ruta} (${formato})`).toEqual([]);

				// D-31: la CSP bloqueaba las fuentes del panel y lo anotaba en la consola de cada pantalla.
				// Solo las violaciones de la CSP: el 404 de /api/viajes/actual cuando no hay viaje en
				// curso tambien sale en la consola (el navegador anota todo 4xx) y es la respuesta prevista.
				const consola = (lhr.audits['errors-in-console'].details as { items?: { source?: string; description?: string }[] } | undefined)?.items ?? [];
				expect
					.soft(consola.filter((e) => e.source === 'security').map((e) => e.description), `violaciones de la CSP en ${ruta} (${formato})`)
					.toEqual([]);
			}
		}
	} finally {
		writeFileSync(path.join(INFORMES, `${grupo}.json`), JSON.stringify(resultados));
		escribirResumen();
	}
}

test('pantallas públicas', async () => {
	const { cerrar } = await navegadorConDepuracion();
	try {
		await auditar('publica', PUBLICAS);
	} finally {
		await cerrar();
	}
});

test('pantallas del cliente', async ({ cliente }) => {
	const { contexto, cerrar } = await navegadorConDepuracion();
	try {
		await iniciarSesion(contexto.pages()[0] ?? (await contexto.newPage()), cliente.credenciales);
		await auditar('cliente', CLIENTE);
	} finally {
		await cerrar();
	}
});

test('panel de administración', async () => {
	const { contexto, cerrar } = await navegadorConDepuracion();
	try {
		await iniciarSesion(contexto.pages()[0] ?? (await contexto.newPage()), ADMIN);
		await auditar('panel', PANEL);
	} finally {
		await cerrar();
	}
});

function escribirResumen(): void {
	const resultados: Resultado[] = GRUPOS.map((g) => path.join(INFORMES, `${g}.json`))
		.filter((archivo) => existsSync(archivo))
		.flatMap((archivo) => JSON.parse(readFileSync(archivo, 'utf8')) as Resultado[]);
	if (resultados.length === 0) return;
	mkdirSync(RESUMEN, { recursive: true });
	writeFileSync(path.join(RESUMEN, 'resultados.json'), JSON.stringify(resultados, null, '\t') + '\n');

	const filas = resultados.map(
		(r) => `| ${r.ruta} | ${r.formato} | ${CATEGORIAS.map((c) => r.puntajes[c] ?? '—').join(' | ')} |`,
	);
	const minimos = CATEGORIAS.map((c) => Math.min(...resultados.map((r) => r.puntajes[c] ?? 100)));
	const fallasAccesibilidad = [...new Set(resultados.flatMap((r) => r.fallas.accessibility))];
	const version = JSON.parse(readFileSync(path.resolve(__dirname, '../node_modules/lighthouse/package.json'), 'utf8')).version;
	const md = [
		'# Lighthouse',
		'',
		`Corrida del ${new Date().toLocaleString('es-AR', { timeZone: 'America/Argentina/Buenos_Aires', hourCycle: 'h23' })} contra ${BASE}, con \`npx playwright test -c lighthouse.config.ts\` (Lighthouse ${version}).`,
		'Celular: la emulación por defecto de Lighthouse (pantalla de 412 px, red y CPU simuladas lentas). Escritorio: su configuración de escritorio.',
		'',
		`| Pantalla | Formato | ${CATEGORIAS.map((c) => NOMBRES[c]).join(' | ')} |`,
		`|---|---|${CATEGORIAS.map(() => '---').join('|')}|`,
		...filas,
		`| **Mínimo** | | ${minimos.map((m) => `**${m}**`).join(' | ')} |`,
		'',
		'## Auditorías de accesibilidad que no pasaron',
		'',
		...(fallasAccesibilidad.length ? fallasAccesibilidad.map((f) => `- ${f}`) : ['Ninguna.']),
		'',
	].join('\n');
	writeFileSync(path.join(RESUMEN, 'resumen.md'), md);
}

import { defineConfig, devices } from '@playwright/test';

/**
 * Escenarios E2E de PeopleBikes.
 *
 * Corren contra la app ya levantada (docker compose up): nginx sirve el front y
 * reenvia /api al backend, asi que con una sola URL alcanza para la UI y para la API
 * que usan los tests para preparar datos.
 *
 * workers: 1 y retries: 0 a proposito: los escenarios comparten la misma base y lo
 * que se quiere demostrar es que pasan siempre a la primera, sin reintentos que
 * escondan un test inestable.
 */
const baseURL = process.env.E2E_BASE_URL ?? 'http://localhost';

export default defineConfig({
	testDir: './tests',
	testMatch: '**/*.spec.ts',
	fullyParallel: false,
	workers: 1,
	retries: 0,
	// En CI un test.only olvidado hace fallar la corrida en vez de saltear el resto.
	forbidOnly: !!process.env.CI,
	timeout: 60_000,
	expect: { timeout: 10_000 },
	reporter: [['list'], ['html', { open: 'never' }]],
	use: {
		baseURL,
		locale: 'es-AR',
		timezoneId: 'America/Argentina/Buenos_Aires',
		/*
		 * Preferencia de "movimiento reducido", que la app respeta (index.css). Sin esto
		 * el estilo de tarjeta por defecto ("Ticket") hace flotar cada .tarjeta en un loop
		 * infinito y Playwright nunca la ve "estable" para hacer clic adentro. Con la
		 * preferencia activa el diseño queda estatico: es un camino real de usuario, no
		 * un atajo, y ademas evita esperar las animaciones de desbloqueo.
		 */
		reducedMotion: 'reduce',
		trace: 'retain-on-failure',
		screenshot: 'only-on-failure',
		actionTimeout: 15_000,
		navigationTimeout: 30_000,
	},
	projects: [
		{
			name: 'chromium',
			use: { ...devices['Desktop Chrome'] },
		},
	],
});

import { defineConfig } from '@playwright/test';
import base from './playwright.config';

/**
 * Lighthouse (punto 38), aparte de los 5 escenarios E2E y del chequeo responsive:
 *   npx playwright test -c lighthouse.config.ts
 * Audita las pantallas publicas, las del cliente y las del panel, en celular y en escritorio,
 * contra la app levantada. El resumen queda en docs/testing/evidencias/lighthouse/ y los
 * informes HTML completos en test-results/lighthouse/.
 */
export default defineConfig({
	...base,
	testDir: './lighthouse',
	reporter: [['list']],
	// Cada auditoria tarda de 10 a 30 s y son ~15 pantallas por dos formatos.
	timeout: 30 * 60_000,
});

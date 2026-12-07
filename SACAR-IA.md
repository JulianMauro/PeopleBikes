# Cómo sacar la sugerencia de respuestas con IA

El 06/12 se sacó de `final-integracion` el botón **Sugerir respuesta con IA** de los tickets, porque la
consigna no lo pedía. Esto explica cómo hacer lo mismo en otra branch, por ejemplo en `final-calidad`.

## 1. Fijarse si esa branch la tiene

En la carpeta del repo, parado en la otra branch:

```
git log --oneline | grep "Gateway de IA"
```

- **No muestra nada:** esa branch nunca tuvo la IA. No hay que hacer nada.
- **Muestra `d59cce9 Gateway de IA y sugerencia de respuesta en los tickets`:** seguí con el paso 2.

## 2. Sacarla con un comando

```
git fetch
git cherry-pick 2b4e0f4
```

`2b4e0f4` es el commit que la saca, en `final-integracion`. `cherry-pick` lo copia en la branch actual.

Si git avisa un conflicto, es porque esa branch cambió alguno de los mismos archivos. Se resuelve a mano
con la lista del paso 3 y después `git cherry-pick --continue`.

## 3. Qué cambia (para revisarlo o hacerlo a mano)

**Se borran:**

- `src/main/java/com/mediconecta/ia/` (carpeta entera: `ClaudeProveedor`, `GatewayIA`, `ProveedorIA`)
- `src/main/java/com/mediconecta/modulos/tickets/ia/` (carpeta entera)
- `src/test/java/com/mediconecta/ia/` (carpeta entera)
- `src/test/java/com/mediconecta/modulos/tickets/ia/` (carpeta entera)

**Se editan:**

| Archivo | Qué se saca |
|---|---|
| `pom.xml` | La dependencia `com.anthropic:anthropic-java` |
| `src/main/resources/application.properties` | El bloque `# --- IA (gateway, paquete ia) ---` con las 4 propiedades `app.ia.*` |
| `docker-compose.yml` | En `backend`, la variable `ANTHROPIC_API_KEY` y su comentario |
| `.env.example` | El bloque `# --- IA: sugerencias de respuesta en los tickets (opcional) ---` |
| `frontend/src/pages/TicketsPage.tsx` | El botón **Sugerir respuesta con IA**, la función `sugerir()` y sus dos estados (`pidiendoIA`, `avisoIA`). El import vuelve a ser `import { ApiError } from '../api/client';` |

## 4. Comprobar

```
./mvnw verify
cd frontend
npm run build
```

Tiene que compilar y pasar todos los tests: en `final-integracion` quedaron 268. Y esto no tiene que encontrar nada:

```
git grep -n -i "GatewayIA\|anthropic\|Sugerir respuesta"
```

Los documentos (manual, registro y faltantes) ya están corregidos en `final-integracion` y no hace falta tocarlos en la otra branch.

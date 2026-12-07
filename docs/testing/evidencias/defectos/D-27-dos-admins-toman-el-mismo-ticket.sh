#!/usr/bin/env bash
# D-27: dos admins toman el mismo ticket al mismo tiempo (HU-13.3 espera 409 para el segundo).
# Cuenta las veces en que los dos reciben 200 y muestra a quien queda asignado. Uso: VUELTAS=25 bash este-archivo.sh
set -euo pipefail
TMPDIR_REPRO=$(mktemp -d)
B=http://localhost
TS=$(date +%s)
json() { python3 -c "import sys,json;print(json.load(sys.stdin)$1)"; }
login() { curl -s -X POST $B/api/auth/login -H 'Content-Type: application/json' -d "{\"email\":\"$1\",\"password\":\"$2\"}" | json "['accessToken']"; }
A1=$(login admin@mediconecta.com admin1234)
curl -s -o /dev/null -w "alta admin2: %{http_code}\n" -X POST $B/api/usuarios -H "Authorization: Bearer $A1" -H 'Content-Type: application/json' \
  -d "{\"nombre\":\"Carrera\",\"apellido\":\"Dos\",\"email\":\"carrera-$TS@grupo3.test\",\"password\":\"CarreraClave2026\",\"dni\":\"${TS: -8}\",\"telefono\":\"1100000000\",\"rol\":\"ADMIN\"}"
A2=$(login carrera-$TS@grupo3.test CarreraClave2026)
curl -s -o /dev/null -w "registro cliente: %{http_code}\n" -X POST $B/api/auth/register -H 'Content-Type: application/json' \
  -d "{\"nombre\":\"Cli\",\"apellido\":\"Carrera\",\"email\":\"cli-carrera-$TS@grupo3.test\",\"password\":\"Cliente2026\",\"dni\":\"$(( ${TS: -8} + 1 ))\",\"telefono\":\"1100000001\"}"
C=$(login cli-carrera-$TS@grupo3.test Cliente2026)
ambos=0; uno=0; otros=0
for i in $(seq 1 ${VUELTAS:-25}); do
  T=$(curl -s -X POST $B/api/tickets -H "Authorization: Bearer $C" -H 'Content-Type: application/json' -d "{\"categoria\":\"BICICLETA\",\"motivo\":\"prueba de carrera $i\"}" | json "['id']")
  curl -s -o "$TMPDIR_REPRO/r1" -w "%{http_code}" -X PATCH $B/api/tickets/$T/tomar -H "Authorization: Bearer $A1" > "$TMPDIR_REPRO/c1" &
  curl -s -o "$TMPDIR_REPRO/r2" -w "%{http_code}" -X PATCH $B/api/tickets/$T/tomar -H "Authorization: Bearer $A2" > "$TMPDIR_REPRO/c2" &
  wait
  c1=$(cat "$TMPDIR_REPRO/c1"); c2=$(cat "$TMPDIR_REPRO/c2")
  if [ "$c1" = 200 ] && [ "$c2" = 200 ]; then
    ambos=$((ambos+1))
    a1=$(json "['adminId']" < "$TMPDIR_REPRO/r1"); a2=$(json "['adminId']" < "$TMPDIR_REPRO/r2")
    final=$(curl -s $B/api/tickets/asignados -H "Authorization: Bearer $A1" | python3 -c "import sys,json;print('admin 1' if any(t['id']==$T for t in json.load(sys.stdin)) else 'admin 2')")
    echo "ticket $T: los dos recibieron 200 (respuesta 1 dice adminId=$a1, respuesta 2 dice adminId=$a2); queda asignado a: $final"
  elif { [ "$c1" = 200 ] && [ "$c2" = 409 ]; } || { [ "$c1" = 409 ] && [ "$c2" = 200 ]; }; then uno=$((uno+1));
  else otros=$((otros+1)); echo "ticket $T: $c1 / $c2"; fi
done
rm -rf "$TMPDIR_REPRO"
echo "resultado: los dos con 200 = $ambos, uno 200 y otro 409 = $uno, otros = $otros"

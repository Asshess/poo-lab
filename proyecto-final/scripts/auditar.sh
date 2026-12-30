#!/usr/bin/env bash
# Auditoría exhaustiva, entera y repetible de Crystal Heist 2D (Java 21 + Maven
# multi-módulo). Adaptación de la plantilla de la skill `auditoria-exhaustiva`
# (origen: scripts/auditar.sh de Draradomile_web, fase 8.5) al stack Java.
#
# Herramientas FIJADAS (mismas versiones aquí y en CI; actualizar ambas):
#   - gitleaks 8.30.1        (secretos en TODO el histórico git)
#   - osv-scanner 2.8.1      (vulnerabilidades conocidas en dependencias)
#   - SpotBugs 4.10.5.0 + JaCoCo 0.8.16 + Surefire  (vía mvn verify, pom.xml)
#   - zizmor (uvx)           (seguridad de GitHub Actions; informativo)
# Los binarios van en ~/tools/bin (o Docker como respaldo).
# Sale con código != 0 si algo falla; lo informativo lo dice y no cuenta.
set -uo pipefail
cd "$(dirname "$0")/.."                      # proyecto-final
ROOT="$(git rev-parse --show-toplevel)"      # raíz del repo (incluye .github/)

export JAVA_HOME="${JAVA_HOME:-$HOME/tools/temurin-21}"
export PATH="$JAVA_HOME/bin:$HOME/tools/apache-maven-3.9.16/bin:$HOME/tools/bin:$PATH"

fallos=0
paso()  { echo; echo "══ $1"; }
falla() { fallos=$((fallos + 1)); }
hay()   { command -v "$1" >/dev/null 2>&1; }

# ── Build, tests y análisis estático ──────────────────────────
paso "Build + tests + SpotBugs + JaCoCo (mvn clean verify)"
# `clean` primero: sin él, SpotBugs puede analizar bytecode rancio de otro
# módulo (F5: un `verify` incremental sobre `server` reportó un
# IL_INFINITE_LOOP FALSO en GameLoop.advance porque el core recompilado no
# se había reanalizado; tras `clean` el hallazgo desaparece). Una auditoría
# contra clases rancio no es una auditoría.
mvn -q clean verify || falla

paso "Cobertura por módulo (JaCoCo, instrucciones)"
for m in core server client; do
  csv="$m/target/site/jacoco/jacoco.csv"
  if [ -f "$csv" ]; then
    awk -F, -v m="$m" 'NR>1{im+=$4;ic+=$5}
      END{if(im+ic>0) printf "  %-7s %.1f%% (%d/%d)\n", m, 100*ic/(im+ic), ic, im+ic}' "$csv"
  else
    echo "  $m: sin reporte (SIN VERIFICAR)"
  fi
done

# ── Secretos e higiene del repo ───────────────────────────────
paso "Secretos en todo el histórico (gitleaks 8.30.1)"
if hay gitleaks; then
  gitleaks git "$ROOT" --no-banner --redact || falla
elif hay docker; then
  docker run --rm -v "$ROOT:/repo" zricethezav/gitleaks:v8.30.1 \
    git /repo --no-banner --redact || falla
else
  echo "  (sin gitleaks ni docker: SIN VERIFICAR)"
fi

paso "Vulnerabilidades en dependencias (osv-scanner 2.8.1)"
# --no-resolve: el enriquecedor de transitivas de osv-scalibr no resuelve los
# módulos SNAPSHOT del reactor (ve.ucab.crystalheist:core) y sale con 127.
# Las transitivas se auditan a mano contra la API de OSV con el árbol resuelto
# de `mvn dependency:list` (lista viva en docs/runbooks/cierre-F2.md).
if hay osv-scanner; then
  osv-scanner scan source -r . --no-resolve || falla
elif hay docker; then
  docker run --rm -v "$PWD:/src:ro" -w /src ghcr.io/google/osv-scanner:v2.8.1 \
    scan source -r . --no-resolve || falla
else
  echo "  (sin osv-scanner ni docker: SIN VERIFICAR)"
fi

paso "Seguridad de GitHub Actions (zizmor) — informativo"
# El ci.yml de la raíz lo comparte el repo con los labs: los hallazgos se
# documentan en docs/runbooks/cierre-F2.md y NO cuentan como fallo de este
# proyecto (cambiar la CI compartida es decisión del equipo).
if [ -d "$ROOT/.github/workflows" ] && hay uvx; then
  # zizmor sale != 0 cuando tiene hallazgos: aquí son informativos (el ci.yml
  # lo comparte el repo con los labs), así que || true evita el falso alarmón.
  (cd "$ROOT" && uvx zizmor --min-severity=medium .github/workflows/ 2>&1 | tail -4) || true
else
  echo "  (sin uvx o sin workflows: SIN VERIFICAR)"
fi

# ── Reglas específicas del proyecto (PROMPT-F2 fase 6) ────────
# Filtra líneas de comentario (Javadoc `*` y `//`): lo prohibido solo cuenta
# en código ejecutable. Acepta `grep -rn` (archivos con `:línea:`) y
# `grep -n` de un solo archivo (`línea:` al inicio).
sin_comentarios() { grep -vE "(^|:)[0-9]+:\s*(\*|//)"; }

paso "Prohibidos: Math.random y ObjectOutputStream (código ejecutable)"
if grep -rnE "Math\.random|ObjectOutputStream" --include="*.java" \
     core/src/main server/src/main client/src/main | sin_comentarios | grep -q .; then
  grep -rnE "Math\.random|ObjectOutputStream" --include="*.java" \
    core/src/main server/src/main client/src/main | sin_comentarios
  falla
else
  echo "  OK: solo aparecen en Javadoc (documentado)"
fi

paso "Prohibido: System.out.println en producción (excepción: dev/SfxGenerator)"
if grep -rn "System\.out\.print" --include="*.java" \
     core/src/main server/src/main client/src/main \
     | sin_comentarios | grep -v "dev/SfxGenerator.java" | grep -q .; then
  grep -rn "System\.out\.print" --include="*.java" \
    core/src/main server/src/main client/src/main \
    | sin_comentarios | grep -v "dev/SfxGenerator.java"
  falla
else
  echo "  OK: único System.out en client/.../dev/SfxGenerator.java (util de desarrollo, sin llamadores)"
fi

paso "Prohibido: synchronized dentro de Room (regla de hilos: un hilo por sala)"
if grep -n "synchronized" server/src/main/java/ve/ucab/crystalheist/server/Room.java \
     | sin_comentarios | grep -q .; then
  grep -n "synchronized" server/src/main/java/ve/ucab/crystalheist/server/Room.java | sin_comentarios
  falla
else
  echo "  OK: sin synchronized en Room.java"
fi

paso "Determinismo: iteraciones sobre HashMap/HashSet (revisión manual)"
# No automatizable con fiabilidad: la lista viva está en docs/runbooks/cierre-F2.md
# (World BFS solo membership, RoomManager ConcurrentHashMap, OnlineView
# nombresPorId/seenProjectiles sin iteración). Se lista para re-visar; se
# descartan las copias deliberadas a TreeMap/LinkedHashMap antes de iterar
# (p. ej. MatchSession:258, que es el arreglo correcto de la regla 4):
grep -rnE "for \(.*: .*(HashMap|HashSet)|\.keySet\(\)|\.entrySet\(\)" --include="*.java" \
  core/src/main server/src/main client/src/main | sin_comentarios \
  | grep -vE "new (Tree|Linked)HashMap|new (Tree|Linked)" || echo "  (sin candidatos)"

echo
if [ "$fallos" -gt 0 ]; then echo "✗ $fallos comprobación(es) con hallazgos."; exit 1; fi
echo "✓ Auditoría completa: sin hallazgos nuevos."
#!/usr/bin/env bash
# Déclenche le job Jenkins « oliveconnect-ci », affiche la console en direct, renvoie le résultat.
# Variables : JENKINS_ADMIN_PASSWORD, GIT_REF, BRANCH_NAME_OVERRIDE, RUN_ZAP (true/false), SECURITY_GATE_MODE, SONAR_GATE_MODE
set -euo pipefail
J="${JENKINS_LOCAL_URL:-http://127.0.0.1:8080}"
AUTH="admin:${JENKINS_ADMIN_PASSWORD:?manquant}"
JOB=oliveconnect-ci
JAR="$(mktemp)"
jget() { node -e 'let s="";process.stdin.on("data",d=>s+=d).on("end",()=>{try{const j=JSON.parse(s);console.log(eval("j."+process.argv[1]))}catch(e){console.log("")}})' "$1"; }

echo "Attente de Jenkins et du job $JOB..."
for i in $(seq 1 120); do
  code="$(curl -s -o /dev/null -w '%{http_code}' -u "$AUTH" "$J/job/$JOB/api/json" || true)"
  [[ "$code" == "200" ]] && break
  sleep 5
done
[[ "$code" == "200" ]] || { echo "Jenkins/job indisponible (HTTP $code)"; exit 1; }

CRUMB_JSON="$(curl -fsS -c "$JAR" -u "$AUTH" "$J/crumbIssuer/api/json")"
CRUMB="$(echo "$CRUMB_JSON" | jget crumb)"; FIELD="$(echo "$CRUMB_JSON" | jget crumbRequestField)"

HDR="$(mktemp)"
curl -fsS -b "$JAR" -u "$AUTH" -H "$FIELD: $CRUMB" -D "$HDR" -o /dev/null -X POST "$J/job/$JOB/buildWithParameters" \
  --data-urlencode "GIT_REF=${GIT_REF:?manquant}" \
  --data-urlencode "BRANCH_NAME_OVERRIDE=${BRANCH_NAME_OVERRIDE:-unknown}" \
  --data-urlencode "RUN_ZAP=${RUN_ZAP:-false}" \
  --data-urlencode "SECURITY_GATE_MODE=${SECURITY_GATE_MODE:-enforce}" \
  --data-urlencode "SONAR_GATE_MODE=${SONAR_GATE_MODE:-enforce}"
QUEUE="$(grep -i '^location:' "$HDR" | tr -d '\r' | awk '{print $2}')"
echo "Build en file : $QUEUE"

NUM=""
for i in $(seq 1 120); do
  NUM="$( (curl -fsS -u "$AUTH" "${QUEUE}api/json" || true) | jget executable.number)" || NUM=""
  [[ -n "$NUM" && "$NUM" != "undefined" ]] && break
  sleep 3
done
[[ -n "$NUM" ]] || { echo "Le build n'a pas démarré"; exit 1; }
echo "Build #$NUM démarré."

START=0
while true; do
  curl -s -u "$AUTH" -D "$HDR" "$J/job/$JOB/$NUM/logText/progressiveText?start=$START" -o /tmp/jenkins-chunk.txt || true
  cat /tmp/jenkins-chunk.txt
  START="$(grep -i '^x-text-size:' "$HDR" | tr -d '\r' | awk '{print $2}')"
  grep -qi '^x-more-data: true' "$HDR" || break
  sleep 3
done

RESULT="$(curl -fsS -u "$AUTH" "$J/job/$JOB/$NUM/api/json" | jget result)"
echo "RÉSULTAT JENKINS : $RESULT"
[[ "$RESULT" == "SUCCESS" ]]

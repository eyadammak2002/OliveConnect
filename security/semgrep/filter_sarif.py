#!/usr/bin/env python3
"""Retire du SARIF Semgrep les résultats supprimés dans le code (« nosemgrep »), avant l'import dans SonarQube.

Pourquoi : Semgrep écrit les résultats supprimés dans le SARIF avec `suppressions: [{kind: inSource}]`, mais SonarQube
ignore cette marque et les importe comme de vraies vulnérabilités. Une exception relue et justifiée dans le code
(commentaire `nosemgrep` + explication) fait alors baisser la note de sécurité à tort.

Garde-fou : rien n'est caché. Les résultats retirés sont listés dans <sortie>.suppressed.json (rapport d'audit,
conservé en artefact) et le nombre est affiché. Seules les suppressions « inSource » (décision écrite dans le code,
visible en revue) sont retirées ; toute autre suppression est conservée.

Usage : python -I security/semgrep/filter_sarif.py reports/semgrep/semgrep.sarif
"""
import json
import sys
from pathlib import Path


def main(path: str) -> int:
    sarif_path = Path(path)
    if not sarif_path.is_file():
        print(f"filter_sarif : fichier absent : {path}", file=sys.stderr)
        return 2
    data = json.loads(sarif_path.read_text(encoding="utf-8"))

    suppressed = []
    for run in data.get("runs", []):
        kept = []
        for res in run.get("results", []):
            kinds = {s.get("kind") for s in res.get("suppressions", [])}
            if "inSource" in kinds:
                loc = (res.get("locations") or [{}])[0].get("physicalLocation", {})
                suppressed.append({
                    "ruleId": res.get("ruleId"),
                    "file": loc.get("artifactLocation", {}).get("uri"),
                    "line": loc.get("region", {}).get("startLine"),
                })
            else:
                kept.append(res)
        run["results"] = kept

    sarif_path.write_text(json.dumps(data, indent=1), encoding="utf-8")
    report = sarif_path.with_suffix(".suppressed.json")
    report.write_text(json.dumps({"count": len(suppressed), "suppressed": suppressed}, indent=1), encoding="utf-8")
    print(f"filter_sarif : {len(suppressed)} résultat(s) supprimé(s) dans le code retiré(s) de l'import SonarQube "
          f"(liste : {report})")
    return 0


if __name__ == "__main__":
    if len(sys.argv) != 2:
        print(__doc__, file=sys.stderr)
        sys.exit(2)
    sys.exit(main(sys.argv[1]))

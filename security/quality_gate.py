#!/usr/bin/env python3
"""Security Quality Gate d'OliveConnect (bibliothèque standard uniquement).

Politique (documentée dans docs/devsecops/SECURITY.md) :
  - secret détecté par Trivy                          -> BLOQUANT
  - vulnérabilité CRITICAL ou HIGH (corrigeable)      -> BLOQUANT (sauf exception .trivyignore non expirée)
  - mauvaise configuration HIGH/CRITICAL (Trivy)      -> BLOQUANT
  - finding Semgrep de sévérité ERROR                 -> BLOQUANT
  - rapport obligatoire absent ou illisible           -> BLOQUANT (jamais de succès silencieux)
Les findings MEDIUM/LOW/WARNING sont listés mais ne bloquent pas.
Mode « report » : même analyse, code de sortie toujours 0 (phase d'adoption).
"""
import argparse
import glob
import json
import os
import sys


def load(path):
    with open(path, encoding="utf-8") as fh:
        return json.load(fh)


def trivy(paths, problems, findings):
    for path in paths:
        try:
            data = load(path)
        except (OSError, ValueError) as exc:
            problems.append(f"rapport Trivy illisible: {path} ({exc})")
            continue
        for res in data.get("Results") or []:
            target = res.get("Target", "?")
            for v in res.get("Vulnerabilities") or []:
                if v.get("Severity") in ("CRITICAL", "HIGH"):
                    findings.append(("VULN", v["Severity"], f"{v.get('VulnerabilityID')} {v.get('PkgName')} "
                                     f"{v.get('InstalledVersion')} -> {v.get('FixedVersion') or 'n/a'}", target, True))
            for s in res.get("Secrets") or []:
                findings.append(("SECRET", s.get("Severity", "HIGH"), f"{s.get('RuleID')} ligne {s.get('StartLine')}", target, True))
            for m in res.get("Misconfigurations") or []:
                if m.get("Status", "FAIL") == "FAIL" and m.get("Severity") in ("CRITICAL", "HIGH"):
                    findings.append(("MISCONFIG", m["Severity"], f"{m.get('ID')} {m.get('Title')}", target, True))
                elif m.get("Status", "FAIL") == "FAIL":
                    findings.append(("MISCONFIG", m.get("Severity", "?"), f"{m.get('ID')} {m.get('Title')}", target, False))


def semgrep(path, problems, findings):
    try:
        data = load(path)
    except (OSError, ValueError) as exc:
        problems.append(f"rapport Semgrep illisible: {path} ({exc})")
        return
    for err in data.get("errors") or []:
        if err.get("level") == "error" or err.get("type") == "SemgrepError":
            findings.append(("SEMGREP-ERR", "INFO", str(err.get("message", ""))[:120], "semgrep", False))
    for r in data.get("results") or []:
        sev = (r.get("extra") or {}).get("severity", "INFO")
        where = f"{r.get('path')}:{(r.get('start') or {}).get('line')}"
        findings.append(("SAST", sev, r.get("check_id", "?").split(".")[-1], where, sev == "ERROR"))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--trivy", nargs="*", default=[], help="rapports Trivy JSON (obligatoires)")
    ap.add_argument("--semgrep", default=None, help="rapport Semgrep JSON (obligatoire s'il est fourni)")
    ap.add_argument("--mode", choices=["enforce", "report"], default="enforce")
    ap.add_argument("--out", default="reports/security/security-gate.json")
    args = ap.parse_args()

    problems, findings = [], []
    trivy_files = [f for pattern in args.trivy for f in (glob.glob(pattern) or [pattern])]
    for f in trivy_files:
        if not os.path.exists(f):
            problems.append(f"rapport obligatoire absent: {f}")
    trivy([f for f in trivy_files if os.path.exists(f)], problems, findings)
    if args.semgrep:
        if os.path.exists(args.semgrep):
            semgrep(args.semgrep, problems, findings)
        else:
            problems.append(f"rapport obligatoire absent: {args.semgrep}")

    blocking = [f for f in findings if f[4]]
    print("=== Security Quality Gate ===")
    for kind, sev, desc, where, block in sorted(findings, key=lambda x: (not x[4], x[0], x[1])):
        print(f"{'BLOQUANT' if block else 'info    '} [{kind:9}] {sev:8} {desc}  ({where})")
    for p in problems:
        print(f"BLOQUANT [RAPPORT  ] {p}")
    print(f"--- {len(blocking)} finding(s) bloquant(s), {len(problems)} problème(s) de rapport, "
          f"{len(findings) - len(blocking)} informatif(s) | mode={args.mode}")

    os.makedirs(os.path.dirname(args.out) or ".", exist_ok=True)
    with open(args.out, "w", encoding="utf-8") as fh:
        json.dump({"mode": args.mode, "blocking": len(blocking), "report_problems": problems,
                   "findings": [dict(zip(("kind", "severity", "description", "where", "blocking"), f)) for f in findings]},
                  fh, indent=2)
    failed = bool(blocking or problems)
    if failed and args.mode == "enforce":
        print("RÉSULTAT : ÉCHEC (mode enforce)")
        return 1
    print("RÉSULTAT : OK" if not failed else "RÉSULTAT : findings présents mais mode=report (non bloquant)")
    return 0


if __name__ == "__main__":
    sys.exit(main())

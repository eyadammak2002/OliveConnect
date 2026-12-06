# Semgrep

Jeux de règles du registre : `p/default`, `p/owasp-top-ten`, `p/java`, `p/typescript`, `p/javascript`, `p/python`, `p/secrets`
(voir le stage `Semgrep` du Jenkinsfile). Sorties : `reports/semgrep/semgrep.json` et `semgrep.sarif`.

- Bloquant (Security Quality Gate) : sévérité **ERROR**. WARNING/INFO : listés, non bloquants.
- Le SARIF est importé dans SonarQube (`sonar.sarifReportPaths`) comme *issues externes* : visibles dans SonarQube
  sans dupliquer les règles propres à Sonar.

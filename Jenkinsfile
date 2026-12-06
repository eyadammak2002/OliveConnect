// OliveConnect — pipeline DevSecOps (Jenkins déclaratif).
// Fonctionne en deux modes :
//   1. CI éphémère sur GitHub Actions (job « oliveconnect-ci », variable CI_EPHEMERAL=true)
//   2. Jenkins permanent sur VM (job multibranche ; BRANCH_NAME fourni par Jenkins)
// Déploiement : Push ACR / Deploy AKS sont DÉSACTIVÉS par défaut (paramètres) et exigent la branche main
// et un build entièrement réussi. Les déploiements Render / Vercel existants ne sont pas touchés.

pipeline {
  agent any

  options {
    timestamps()
    ansiColor('xterm')
    timeout(time: 90, unit: 'MINUTES')
    buildDiscarder(logRotator(numToKeepStr: '15'))
    disableConcurrentBuilds()
  }

  parameters {
    string(name: 'GIT_REF', defaultValue: '', description: 'CI éphémère : commit à construire')
    string(name: 'BRANCH_NAME_OVERRIDE', defaultValue: '', description: 'CI éphémère : nom de la branche (main, PR-12, ...)')
    choice(name: 'SECURITY_GATE_MODE', choices: ['enforce', 'report'], description: 'enforce = bloque ; report = journalise seulement')
    choice(name: 'SONAR_GATE_MODE', choices: ['enforce', 'report'], description: 'Quality Gate SonarQube')
    booleanParam(name: 'RUN_ZAP', defaultValue: false, description: 'Scan passif OWASP ZAP des URLs autorisées')
    string(name: 'ZAP_TARGETS', defaultValue: 'https://olive-connect.vercel.app,https://oliveconnect-api.onrender.com', description: 'URLs OliveConnect autorisées uniquement, séparées par des virgules')
    booleanParam(name: 'PUSH_TO_ACR', defaultValue: false, description: 'Pousser les images vers Azure Container Registry (main uniquement)')
    booleanParam(name: 'DEPLOY_TO_AKS', defaultValue: false, description: 'Déployer sur AKS staging (main uniquement)')
  }

  environment {
    CI_CACHE    = '/opt/jenkins/cache'
    MVN_ARGS    = '-B -ntp -Dmaven.repo.local=/tmp/.m2/repository'
    JACOCO      = 'org.jacoco:jacoco-maven-plugin:0.8.13'
    TRIVY_IMG   = 'aquasec/trivy:0.77.0'
    SEMGREP_IMG = 'semgrep/semgrep:latest'
    SCANNER_IMG = 'sonarsource/sonar-scanner-cli:latest'
    ZAP_IMG     = 'ghcr.io/zaproxy/zaproxy:stable'
    TRIVY_SCAN  = '--severity HIGH,CRITICAL --ignore-unfixed --ignorefile security/trivy/.trivyignore --skip-dirs node_modules,.venv,.angular,target,dist,reports,.scannerwork'
  }

  stages {

    stage('Checkout') {
      steps {
        checkout scm
        script {
          env.EFFECTIVE_BRANCH = env.BRANCH_NAME ?: (params.BRANCH_NAME_OVERRIDE ?: 'unknown')
          env.GIT_SHORT = sh(returnStdout: true, script: 'git rev-parse --short=8 HEAD').trim()
          env.IS_MAIN = (env.EFFECTIVE_BRANCH == 'main') ? 'true' : 'false'
        }
        // Les répertoires de cache doivent exister AVANT d'être montés (sinon Docker les crée en root).
        sh 'mkdir -p reports/semgrep reports/trivy reports/zap reports/security "$CI_CACHE"/m2 "$CI_CACHE"/npm "$CI_CACHE"/pip "$CI_CACHE"/trivy'
        echo "Branche=${env.EFFECTIVE_BRANCH} commit=${env.GIT_SHORT}"
      }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Phase 1 — construction, tests et premiers scans EN PARALLÈLE (les 5 branches sont indépendantes).
    // Chaque branche garde son propre catchError : une branche rouge n'interrompt pas les autres (pas de failFast),
    // le rapport final contient donc toujours tous les résultats.
    // ---------------------------------------------------------------------------------------------------------------
    stage('Build, tests et scans (parallèle)') {
      parallel {

        stage('Backend') {
          stages {
            stage('Backend Build') {
              agent { docker { image 'maven:3.9-eclipse-temurin-21'; reuseNode true; args "-e HOME=/tmp -v ${CI_CACHE}/m2:/tmp/.m2" } }
              steps {
                catchError(buildResult: 'FAILURE', stageResult: 'FAILURE') {
                  // Maven Central répond parfois 429 aux machines partagées de GitHub : jusqu'à 3 essais.
                  retry(3) { dir('oliveconnectBE') { sh 'mvn $MVN_ARGS -DskipTests package' } }
                }
              }
            }
            stage('Backend Unit Tests') {
              agent { docker { image 'maven:3.9-eclipse-temurin-21'; reuseNode true; args "-e HOME=/tmp -v ${CI_CACHE}/m2:/tmp/.m2" } }
              steps {
                catchError(buildResult: 'FAILURE', stageResult: 'FAILURE') {
                  // OliveconnectBeApplicationTests charge tout le contexte Spring et exige une vraie base Astra DB + secrets :
                  // exclu de la CI (exception documentée dans docs/devsecops/SECURITY.md). Les 116 autres tests s'exécutent.
                  // 3 essais pour les téléchargements Maven (429) ; un vrai test en échec échoue aussi après 3 essais.
                  retry(3) {
                    dir('oliveconnectBE') {
                      sh '''mvn $MVN_ARGS ${JACOCO}:prepare-agent test ${JACOCO}:report \
                            -Dtest='!OliveconnectBeApplicationTests' -Dsurefire.failIfNoSpecifiedTests=false'''
                    }
                  }
                }
              }
            }
          }
        }

        stage('Frontend') {
          stages {
            stage('Frontend Build') {
              agent { dockerfile { filename 'docker/ci/Dockerfile.node-chrome'; dir '.'; reuseNode true; args "-e HOME=/tmp -v ${CI_CACHE}/npm:/tmp/.npm" } }
              steps {
                catchError(buildResult: 'FAILURE', stageResult: 'FAILURE') {
                  dir('oliveconnectFE') {
                    sh 'npm ci --no-audit --no-fund --cache /tmp/.npm'
                    sh 'npx ng build --configuration production'
                  }
                }
              }
            }
            stage('Frontend Tests') {
              agent { dockerfile { filename 'docker/ci/Dockerfile.node-chrome'; dir '.'; reuseNode true; args "-e HOME=/tmp -v ${CI_CACHE}/npm:/tmp/.npm" } }
              steps {
                catchError(buildResult: 'FAILURE', stageResult: 'FAILURE') {
                  dir('oliveconnectFE') {
                    sh 'npx ng test --watch=false --code-coverage --karma-config=karma.conf.js'
                  }
                }
              }
            }
          }
        }

        stage('AI') {
          stages {
            stage('AI Build') {
              agent { docker { image 'python:3.11-slim'; reuseNode true; args "-e HOME=/tmp -v ${CI_CACHE}/pip:/tmp/.cache/pip" } }
              steps {
                catchError(buildResult: 'FAILURE', stageResult: 'FAILURE') {
                  dir('oliveconnect-ai') {
                    sh 'python -m venv .venv && .venv/bin/pip install --quiet -r requirements.txt -r requirements-dev.txt'
                  }
                }
              }
            }
            stage('AI Tests') {
              agent { docker { image 'python:3.11-slim'; reuseNode true; args '-e HOME=/tmp' } }
              steps {
                catchError(buildResult: 'FAILURE', stageResult: 'FAILURE') {
                  dir('oliveconnect-ai') {
                    sh '.venv/bin/python -m pytest tests --cov=app --cov-report=xml:coverage.xml --junitxml=pytest-report.xml'
                    // Chemins relatifs à la racine du dépôt : SonarScanner s'exécute dans un autre conteneur.
                    sh "sed -i -e '/<source>/d' -e 's#filename=\"app.py\"#filename=\"oliveconnect-ai/app.py\"#' coverage.xml"
                  }
                }
              }
            }
          }
        }

        // Semgrep doit être terminé AVANT SonarQube (phase 2) : son rapport SARIF est importé dans SonarQube (issues externes).
        stage('Semgrep') {
          steps {
            catchError(buildResult: 'FAILURE', stageResult: 'FAILURE') {
              sh '''
                docker run --rm -u "$(id -u):$(id -g)" -e HOME=/tmp -e SEMGREP_SEND_METRICS=off -v "$PWD:/src" -w /src ${SEMGREP_IMG} \
                  semgrep scan --metrics=off --quiet \
                  --config p/default --config p/owasp-top-ten --config p/java --config p/typescript \
                  --config p/javascript --config p/python --config p/secrets \
                  --exclude node_modules --exclude .venv --exclude .angular --exclude dist --exclude target --exclude reports --exclude .data \
                  --json-output=reports/semgrep/semgrep.json --sarif-output=reports/semgrep/semgrep.sarif \
                  oliveconnectBE/src oliveconnectFE/src oliveconnect-ai/app.py oliveconnect-ai/download_model.py
                # SonarQube ignore les suppressions « nosemgrep » du SARIF : on retire ces résultats (déjà relus et justifiés dans
                # le code) avant l'import ; la liste reste dans reports/semgrep/semgrep.suppressed.json (audit).
                docker run --rm -u "$(id -u):$(id -g)" -e HOME=/tmp -v "$PWD:/src" -w /src python:3.11-slim \
                  python -I security/semgrep/filter_sarif.py reports/semgrep/semgrep.sarif
              '''
            }
          }
        }

        stage('Trivy Secret Scan') {
          steps {
            catchError(buildResult: 'FAILURE', stageResult: 'FAILURE') {
              sh '''
                docker run --rm -u "$(id -u):$(id -g)" -e HOME=/tmp -e TRIVY_CACHE_DIR=/cache \
                  -v "${CI_CACHE}/trivy:/cache" -v "${CI_CACHE}/m2:/tmp/.m2:ro" -v "$PWD:/src" -w /src ${TRIVY_IMG} \
                  fs --no-progress --offline-scan --scanners secret --skip-dirs node_modules,.venv,.angular,target,dist,reports,.scannerwork \
                  --format json --output reports/trivy/trivy-secrets.json .
              '''
            }
          }
        }
      }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Phase 2 — dépend de la phase 1 : SonarQube a besoin des couvertures (JaCoCo, lcov, coverage.xml) et du SARIF Semgrep ;
    // Trivy « fs » lit le cache Maven rempli par « Backend Build ». Les images Docker, elles, sont indépendantes.
    // ---------------------------------------------------------------------------------------------------------------
    stage('Analyses et images (parallèle)') {
      parallel {

        stage('SonarQube') {
          stages {
            stage('SonarQube Analysis') {
              when { expression { env.SONAR_ANALYZE_ALL == 'true' || env.IS_MAIN == 'true' } }
              steps {
                catchError(buildResult: 'FAILURE', stageResult: 'FAILURE') {
                  withSonarQubeEnv('SonarQube') {
                    sh '''
                      docker run --rm -u "$(id -u):$(id -g)" --network cicd-net \
                        -e SONAR_HOST_URL="$SONAR_HOST_URL" -e SONAR_TOKEN="$SONAR_AUTH_TOKEN" \
                        -v "$PWD:/usr/src" ${SCANNER_IMG} \
                        -Dsonar.scm.disabled=true -Dsonar.working.directory=/usr/src/.scannerwork
                    '''
                  }
                }
              }
            }
            stage('SonarQube Quality Gate') {
              when { expression { env.SONAR_ANALYZE_ALL == 'true' || env.IS_MAIN == 'true' } }
              steps {
                // catchError : un Quality Gate rouge fait échouer le build SANS empêcher les scans Trivy et la gate de sécurité.
                catchError(buildResult: 'FAILURE', stageResult: 'FAILURE') {
                  timeout(time: 5, unit: 'MINUTES') {
                    script {
                      def qg = waitForQualityGate()
                      echo "SonarQube Quality Gate : ${qg.status}"
                      if (qg.status != 'OK') {
                        if (params.SONAR_GATE_MODE == 'enforce') {
                          error "Quality Gate SonarQube non respecté (${qg.status})"
                        } else {
                          unstable "Quality Gate SonarQube non respecté (${qg.status}) - mode report"
                        }
                      }
                    }
                  }
                }
              }
              post {
                always {
                  // SonarQube est éphémère sur GitHub Actions : on exporte les résultats pour qu'ils restent consultables (artefacts).
                  catchError(buildResult: 'SUCCESS', stageResult: 'SUCCESS') {
                    withSonarQubeEnv('SonarQube') {
                      sh '''
                        mkdir -p reports/sonar
                        M="ncloc,bugs,vulnerabilities,code_smells,security_hotspots,coverage,duplicated_lines_density,reliability_rating,security_rating,sqale_rating,alert_status"
                        curl -fsS -u "$SONAR_AUTH_TOKEN:" "$SONAR_HOST_URL/api/measures/component?component=oliveconnect&metricKeys=$M" -o reports/sonar/measures.json || true
                        curl -fsS -u "$SONAR_AUTH_TOKEN:" "$SONAR_HOST_URL/api/qualitygates/project_status?projectKey=oliveconnect" -o reports/sonar/quality-gate.json || true
                        curl -fsS -u "$SONAR_AUTH_TOKEN:" "$SONAR_HOST_URL/api/issues/search?componentKeys=oliveconnect&resolved=false&ps=500&facets=types,severities" -o reports/sonar/issues.json || true
                      '''
                    }
                  }
                }
              }
            }
          }
        }

        stage('Trivy Filesystem Scan') {
          steps {
            catchError(buildResult: 'FAILURE', stageResult: 'FAILURE') {
              // Dépendances (pom, package-lock, requirements) + mauvaises configurations (Dockerfiles, YAML).
              sh '''
                docker run --rm -u "$(id -u):$(id -g)" -e HOME=/tmp -e TRIVY_CACHE_DIR=/cache \
                  -v "${CI_CACHE}/trivy:/cache" -v "${CI_CACHE}/m2:/tmp/.m2:ro" -v "$PWD:/src" -w /src ${TRIVY_IMG} \
                  fs --no-progress --offline-scan --scanners vuln,misconfig ${TRIVY_SCAN} \
                  --format json --output reports/trivy/trivy-fs.json .
              '''
            }
          }
        }

        stage('Images') {
          stages {
            stage('Docker Build') {
              steps {
                catchError(buildResult: 'FAILURE', stageResult: 'FAILURE') {
                  sh '''
                    for i in 1 2 3; do
                      docker build -f oliveconnectBE/Dockerfile.hardened -t oliveconnect-be:${GIT_SHORT} oliveconnectBE && break
                      [ "$i" = 3 ] && exit 1
                      echo "docker build backend : nouvel essai ($i/3) dans 20 s"; sleep 20
                    done
                    docker build -t oliveconnect-fe:${GIT_SHORT} oliveconnectFE
                    docker build -t oliveconnect-ai:${GIT_SHORT} oliveconnect-ai
                  '''
                }
              }
            }
            stage('Trivy Image Scan') {
              steps {
                catchError(buildResult: 'FAILURE', stageResult: 'FAILURE') {
                  sh '''
                    for app in be fe ai; do
                      docker save oliveconnect-${app}:${GIT_SHORT} -o reports/trivy/image-${app}.tar
                      docker run --rm -u "$(id -u):$(id -g)" -e HOME=/tmp -e TRIVY_CACHE_DIR=/cache \
                        -v "${CI_CACHE}/trivy:/cache" -v "$PWD:/src" -w /src ${TRIVY_IMG} \
                        image --no-progress --scanners vuln --severity HIGH,CRITICAL --ignore-unfixed \
                        --ignorefile security/trivy/.trivyignore --input reports/trivy/image-${app}.tar \
                        --format json --output reports/trivy/trivy-image-${app}.json
                      rm -f reports/trivy/image-${app}.tar
                    done
                  '''
                }
              }
            }
          }
        }
      }
    }

    stage('Security Quality Gate') {
      agent { docker { image 'python:3.11-slim'; reuseNode true; args '-e HOME=/tmp' } }
      steps {
        script {
          def rc = sh(returnStatus: true, script: """
            python -I security/quality_gate.py \
              --trivy reports/trivy/trivy-fs.json reports/trivy/trivy-secrets.json 'reports/trivy/trivy-image-*.json' \
              --semgrep reports/semgrep/semgrep.json \
              --mode ${params.SECURITY_GATE_MODE} --out reports/security/security-gate.json
          """)
          if (rc != 0) { error 'Security Quality Gate : findings bloquants (voir reports/security/security-gate.json)' }
        }
      }
    }

    stage('Push to Azure Container Registry') {
      when { allOf {
        expression { env.IS_MAIN == 'true' }
        expression { params.PUSH_TO_ACR }
        expression { currentBuild.currentResult == 'SUCCESS' }
      } }
      steps {
        // NON TESTÉ : nécessite un abonnement Azure et les credentials Jenkins « azure-sp », « azure-tenant », « acr-name ».
        withCredentials([usernamePassword(credentialsId: 'azure-sp', usernameVariable: 'AZ_CLIENT_ID', passwordVariable: 'AZ_CLIENT_SECRET'),
                         string(credentialsId: 'azure-tenant', variable: 'AZ_TENANT'),
                         string(credentialsId: 'acr-name', variable: 'ACR_NAME')]) {
          sh '''
            TOKEN=$(docker run --rm -e AZ_CLIENT_ID -e AZ_CLIENT_SECRET -e AZ_TENANT mcr.microsoft.com/azure-cli sh -c \
              'az login --service-principal -u "$AZ_CLIENT_ID" -p "$AZ_CLIENT_SECRET" --tenant "$AZ_TENANT" >/dev/null && az acr login -n '"$ACR_NAME"' --expose-token --output tsv --query accessToken')
            echo "$TOKEN" | docker login "$ACR_NAME.azurecr.io" -u 00000000-0000-0000-0000-000000000000 --password-stdin
            for app in be fe ai; do
              docker tag oliveconnect-${app}:${GIT_SHORT} $ACR_NAME.azurecr.io/oliveconnect-${app}:${GIT_SHORT}
              docker push $ACR_NAME.azurecr.io/oliveconnect-${app}:${GIT_SHORT}
            done
          '''
        }
      }
    }

    stage('Deploy to AKS') {
      when { allOf {
        expression { env.IS_MAIN == 'true' }
        expression { params.DEPLOY_TO_AKS }
        expression { currentBuild.currentResult == 'SUCCESS' }
        expression { fileExists('kubernetes/overlays/staging/kustomization.yaml') }
      } }
      steps {
        // NON TESTÉ : manifestes Kubernetes prévus en Phase 8 ; AKS non créé.
        input message: 'Déployer sur AKS (staging) ?', ok: 'Déployer'
        echo 'Déploiement AKS : à finaliser en Phase 7/8 (cluster et manifestes inexistants).'
      }
    }

    stage('OWASP ZAP Scan') {
      when { expression { params.RUN_ZAP } }
      steps {
        // Scan de BASE (passif : exploration + règles passives). Aucune attaque active.
        // Cibles limitées aux URLs OliveConnect fournies en paramètre.
        catchError(buildResult: 'UNSTABLE', stageResult: 'UNSTABLE') {
          sh '''
            i=0
            for url in $(echo "${ZAP_TARGETS}" | tr ',' ' '); do
              i=$((i+1))
              docker run --rm -u "$(id -u):$(id -g)" -v "$PWD/reports/zap:/zap/wrk:rw" -v "$PWD/security/zap:/zap/conf:ro" ${ZAP_IMG} \
                zap-baseline.py -t "$url" -c /zap/conf/baseline.conf -m 3 -I \
                -J zap-$i.json -r zap-$i.html || true
            done
          '''
        }
      }
    }

    stage('Publish Reports') {
      steps {
        archiveArtifacts artifacts: 'reports/**, oliveconnectBE/target/site/jacoco/**, oliveconnectFE/coverage/lcov.info, oliveconnect-ai/coverage.xml', allowEmptyArchive: true
        script {
          if (fileExists('reports/zap')) {
            publishHTML(target: [reportDir: 'reports/zap', reportFiles: 'zap-1.html', reportName: 'OWASP ZAP', allowMissing: true, keepAll: true, alwaysLinkToLastBuild: true])
          }
        }
      }
    }
  }

  post {
    always {
      junit allowEmptyResults: true, testResults: 'oliveconnectBE/target/surefire-reports/*.xml, oliveconnect-ai/pytest-report.xml'
      archiveArtifacts artifacts: 'reports/**', allowEmptyArchive: true
    }
    success { echo 'Pipeline OK.' }
    failure { echo 'Pipeline en échec : consulter les étapes en rouge et reports/security/security-gate.json.' }
  }
}

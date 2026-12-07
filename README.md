# word-stats

A web service that counts the lines, words and characters of a text, finds its most frequent words and keeps every
result in PostgreSQL. The repository also holds its whole delivery pipeline: security checks, three test suites, a
Docker image published to GHCR and an Ansible deployment to a remote server, all in one GitHub Actions workflow.

Homework 1 and 2 (the console version of the program) are kept under the Git tags `hw1` and `hw2`.

## API

| Method and path | What it does |
|---|---|
| `POST /api/analyses` | body `{"text": "...", "top": 5}`; analyses the text, saves the result, answers `201` with `Location` |
| `GET /api/analyses/{id}` | a saved analysis, or `404` |
| `GET /api/analyses?limit=20` | the newest analyses first, without their word lists (`limit` 1 to 100) |
| `GET /` | a web page with a form and the recent analyses |
| `GET /actuator/health` | `UP` when the application and its database work |
| `GET /actuator/info` | the version of the running image, for example `{"app":{"version":"sha-961cc09"}}` |

```bash
curl -si localhost:8080/api/analyses -H 'Content-Type: application/json' \
  -d '{"text": "the fox and the dog\nthe end", "top": 2}'
```

```json
{"id":1,"createdAt":"2026-12-07T10:00:00Z","top":2,"lines":2,"words":7,"characters":27,
 "topWords":[{"word":"the","count":3},{"word":"and","count":1}]}
```

`text` must not be blank and holds at most 100 000 characters (UTF-16 units, as Java's `String.length()` counts
them). `top` is 1 to 100, 10 when omitted. A word is a run of letters and digits in any alphabet; an apostrophe or a
hyphen between letters stays inside the word, and case is ignored. Words with the same count go in alphabetical
order. Every error is an RFC 9457 problem (`application/problem+json`), and invalid fields are listed under
`errors`.

## Run it locally

You need JDK 21 or newer and Docker.

```bash
export POSTGRES_PASSWORD=$(openssl rand -hex 16)
docker compose up -d --build --wait     # the image and PostgreSQL, on 127.0.0.1:8080
open http://localhost:8080
docker compose down -v
```

`compose.yaml` builds the image from the Dockerfile, starts `postgres:17.9-alpine` and waits for both health checks.
Set `IMAGE` to run a published image instead, for example `IMAGE=ghcr.io/krasnopolskiy/word-stats:latest`.

## Tests

| Suite | Command | What it checks |
|---|---|---|
| unit | `./gradlew test` | the text analyzer and the controller (validation, errors, defaults) on MockMvc, no database |
| integration | `./gradlew integrationTest` | the whole application with PostgreSQL in Testcontainers: migrations, saving and reading analyses, the HTTP API, health and version |
| e2e | `./gradlew e2eTest` | a user's journey against a running deployment at `E2E_BASE_URL` (default `http://localhost:8080`): open the page, analyse a text, open the saved analysis, find it in the list, get an error for an empty text |

`./gradlew check` runs the unit and integration suites. Reports land in `build/reports/tests/<suite>/`.

## Docker image

The `Dockerfile` has two stages. The build stage (`eclipse-temurin:21-jdk`) builds the jar with the Gradle wrapper
and splits it into Spring Boot layers. The runtime stage (`eclipse-temurin:21-jre-alpine`) gets the patched Alpine
packages, a JRE and those layers only, so the sources, Gradle and the JDK never reach it. It runs as the
unprivileged user `10001`, listens on port 8080 and checks itself at `/actuator/health`.

Images are public at `ghcr.io/krasnopolskiy/word-stats`:

| Tag | Points to |
|---|---|
| `sha-<commit>` | the image built from that commit; never moves, the deployment uses it |
| `latest` | the newest build of `main` or the newest release |
| `X.Y.Z`, `X.Y` | a release from the Git tag `vX.Y.Z`, for example `1.0.1` and `1.0` |

```bash
docker pull ghcr.io/krasnopolskiy/word-stats:latest
docker image inspect ghcr.io/krasnopolskiy/word-stats:latest --format '{{index .Config.Labels "org.opencontainers.image.version"}}'

# run it with its database
POSTGRES_PASSWORD=$(openssl rand -hex 16) IMAGE=ghcr.io/krasnopolskiy/word-stats:latest \
  docker compose up -d --no-build --wait
curl -s localhost:8080/actuator/info
```

## Pipeline

`.github/workflows/ci-cd.yml` runs on pull requests to `main`, on pushes to `main`, on `v*` tags and by hand.

```
secrets (Gitleaks) ─────────────────────────────────────────┐
sast (CodeQL) ──────────────────────────────────────────────┤
sca (Trivy on gradle.lockfile, dependency review) ──────────┤
iac-lint (Hadolint, ansible-lint) ──────────────────────────┤
test (unit + integration) ──> image ──┬─> image-scan ───────┤
                                      └─> e2e ──────────────┴─> publish ──> deploy
```

| Job | What it does |
|---|---|
| `secrets` | Gitleaks over every commit |
| `sast` | CodeQL, security and quality queries for Java |
| `sca` | Trivy over `gradle.lockfile` (direct and transitive dependencies), the dependency graph for GitHub and, on pull requests, dependency review |
| `iac-lint` | Hadolint for the Dockerfile, ansible-lint (production profile) for the playbook |
| `test` | unit and integration tests |
| `image` | builds the image once and hands it to the next jobs as an artifact |
| `image-scan` | Trivy over the operating system packages and the jars of that image |
| `e2e` | starts that image with PostgreSQL and runs the e2e suite against it |
| `publish` | pushes that same image to GHCR (only `main`, `v*` tags or a manual run from `main`); when the commit is already published, as for a release tag on a commit of `main`, it adds the new tags to the existing image instead |
| `deploy` | deploys it to the server with Ansible and checks it from outside (after `publish` only) |

The cheap independent checks run first and in parallel. The image is built only from code that passed the tests,
published only when every check passed, and deployed only from the registry by its immutable `sha-*` tag. A failed
job skips everything that depends on it, so nothing unchecked is published or deployed. The pipeline fails on any
secret Gitleaks finds, on a HIGH or CRITICAL vulnerability that has a fix (accepted ones go to `.trivyignore` with a
reason), on a failing test and on a lint warning. CodeQL only reports.

Where to look: findings of CodeQL, Gitleaks, Trivy, Hadolint and ansible-lint are in the Security tab (Code
scanning) and in the run's artifacts; test results are checks on the commit and artifacts; each job writes a short
summary on the run page.

Third-party actions are pinned to commit SHAs and the scanners to image digests.

## Deployment

`ansible/deploy.yml` runs PostgreSQL and the application as Docker containers on one host: a private network
`word-stats`, a volume for the database, the application published on `127.0.0.1:8080` only. It waits for both
health checks and checks that `/actuator/info` reports the requested tag. The playbook uses `community.docker`
modules and is idempotent: a second run with the same tag reports `changed=0`, and the `deploy` job checks that on
every deployment.

The server is an [instabox](https://instabox.sh) sandbox. It pauses when idle and is reached over an SSH gateway
that authenticates with short-lived tokens, so the `deploy` job

1. wakes the sandbox through the instabox API and publishes port 8080 as an HTTPS address;
2. issues an SSH token valid for one hour, masks it in the log and fills `ansible/inventory.example.ini` with it and
   the pinned host key of the gateway (`ansible/ci-inventory.sh`, in a temporary directory);
3. runs the playbook, runs it again and fails unless nothing changed;
4. checks the version and walks the e2e journey through the public address.

Secrets and settings live in the `production` environment of the repository, which only `main` and `v*` tags may
deploy to:

| Name | Kind | What it is |
|---|---|---|
| `INSTABOX_API_KEY` | secret | instabox API key with `machines:read` and `machines:write` |
| `POSTGRES_PASSWORD` | secret | the database password |
| `INSTABOX_SANDBOX` | variable | the name of the sandbox |
| `INSTABOX_KNOWN_HOSTS` | variable | the `known_hosts` line of `ssh.instabox.sh:2222` |

PostgreSQL takes `POSTGRES_PASSWORD` only when it creates its volume; changing the secret later does not change the
password inside the database.

To deploy by hand to any Docker host with SSH access, fill the inventory template and run:

```bash
cd ansible
ansible-galaxy collection install -r requirements.yml
POSTGRES_PASSWORD=... ansible-playbook -i inventory.ini deploy.yml -e app_image_tag=sha-<commit>
```

To roll back, rerun the `deploy` job of an earlier successful run: it deploys that run's `sha-*` tag.

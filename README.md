# Microservices on AWS EKS: a demo deployment

> **Demo project.** A demo of deploying a microservices stack on AWS EKS with Docker and Kubernetes. It is not a real
> product and not production code: no real data, no real users, and the passwords in it are demo placeholders.

The stack is a React front end and a Spring Boot API gateway in front of three Spring Boot backend services, backed by
Elasticsearch, PostgreSQL, Redis and RabbitMQ. Every part runs as a Docker image; the same images and the same
environment variables run locally with docker-compose and on Kubernetes (EKS). All code is written for this demo (no
company code, no company data).

```
browser -> web (nginx, React) ----> gateway -> search-service   -> Elasticsearch, Redis, RabbitMQ (feed)
              runtime config:             |--> account-service  -> PostgreSQL (database "account")
              API_BASE_URL                '--> checkout-service -> PostgreSQL (database "checkout")
                                                                 -> search-service, account-service (REST)
```

| Part | What it does |
|---|---|
| `web` | React 19 + Vite, served by unprivileged nginx on 8080. Search, product detail, cart, order, register / sign in. The gateway address is **runtime config** (`API_BASE_URL` becomes `/config.js` when the container starts), so one image serves every environment. |
| `gateway` | Spring Cloud Gateway (WebMVC). Routes `/api/products/**`, `/api/accounts/**`, `/api/carts/**` and `/api/orders/**`. CORS for the web origin. Nothing else is routed (`/actuator`, `/internal`). |
| `search-service` | Indexes into Elasticsearch (REST, versioned index `products-v1` behind the alias `products`), searches name / author / description with typo tolerance, caches product detail in Redis (fails open), and consumes product messages from RabbitMQ (queue `products.import`, with a dead-letter queue) like a PIM feed. 24 sample products are seeded when the index is empty. |
| `account-service` | Register and log in (BCrypt, Flyway, PostgreSQL). No tokens, no sessions: this is a lab. |
| `checkout-service` | Carts and orders (Flyway, PostgreSQL). Prices come from search-service at order time, the customer is checked with account-service. A cart can be checked out once. |

Stack: Java 25 (LTS), Spring Boot 4.2, Spring Cloud 2026.0, Elasticsearch 9.5, PostgreSQL 17, Redis 7.2, RabbitMQ 4, Node 24.

## Run it locally

Needs only Docker (everything is built inside Docker, no JDK / Maven / Node on the host). The stack is isolated from other
local stacks: own project name, `tw-*` containers, network and volumes, and unusual ports on 127.0.0.1.

Behind a TLS-inspecting proxy, put the proxy's root certificate (public certificate only) in each `<service>/certs/`
folder as a `.crt` file, so the Docker build can verify Maven / npm downloads. It is used in the build stage only, never
ends up in an image, and is never committed (`.gitignore`).

```powershell
docker-compose -p testwebsite-lab up --build -d
.\scripts\smoke-test.ps1            # end-to-end check through the gateway
```

Open http://localhost:38080. Stop with `docker-compose -p testwebsite-lab down` (add `-v` to delete the data too).

| What | Address |
|---|---|
| Web | http://localhost:38080 |
| Gateway (the API) | http://localhost:38081 |
| search / account / checkout (direct, for debugging) | http://localhost:38082 / 38083 / 38084 |
| Elasticsearch | http://localhost:39200 |
| PostgreSQL | localhost:35432 (user `postgres`, databases `account`, `checkout`) |
| Redis | localhost:36379 |
| RabbitMQ AMQP / management UI | localhost:35672 / http://localhost:35673 |

Lab-only passwords are in `.env.example` (defaults are built into the compose file).

Feed a product through RabbitMQ, then search for it:

```powershell
.\scripts\publish-test-product.ps1 -Name "My Feed Book" -Author "Me"
# http://localhost:38081/api/products?q=feed
```

## Run it on Kubernetes locally

The same images on the Kubernetes of Docker Desktop (Settings > Kubernetes > Enable, kubeadm), 1 pod per service.
The manifests are in `k8s/`: `base` (every environment) and the overlays `local` and `aws` (2 pods per service, spread
over the nodes, with a PodDisruptionBudget). Elasticsearch runs through the ECK operator, Traefik is the local ingress.
How it all fits together, file by file and with diagrams: [docs/kubernetes.md](docs/kubernetes.md).

```powershell
docker-compose -p testwebsite-lab build     # once: the 5 images, tag "local"
docker-compose -p testwebsite-lab stop      # the compose stack and Kubernetes do not need to run together
.\scripts\k8s-local-up.ps1                  # ECK operator, Traefik, the stack; waits until everything is ready
```

| What | Address |
|---|---|
| Web | http://app.localhost |
| API (gateway) | http://api.app.localhost |

Passwords come from `k8s/overlays/local/secrets.env` (git-ignored, created from `secrets.env.example`); on AWS the same
Secret `app-secrets` is filled from AWS Secrets Manager. Smoke test against the cluster (the feed check needs the
RabbitMQ API, so forward it first in a second window):

```powershell
kubectl --context docker-desktop -n demo port-forward svc/rabbitmq 35673:15672
.\scripts\smoke-test.ps1 -GatewayUrl http://localhost -HostHeader api.app.localhost -WebOrigin http://app.localhost
```

Remove it with `.\scripts\k8s-local-down.ps1` (add `-All` to also remove the ECK operator and Traefik).

## Tests

- Unit tests of every Java service run inside `docker build` (a failing test fails the image build).
- `scripts/smoke-test.ps1` is the integration test: search, typo tolerance, cache, RabbitMQ feed, register / login, cart,
  order totals, double checkout, gateway rules, CORS. It also works against AWS later (`-GatewayUrl`, `-HostHeader`).

## Configuration (the same variables everywhere)

Every service reads its settings from environment variables: docker-compose now, a ConfigMap / Secret on Kubernetes later.

| Service | Variables |
|---|---|
| all Java services | listen on **8080** (traffic) and **8081** (actuator: `/actuator/health/liveness`, `/actuator/health/readiness`; never published or routed) |
| search-service | `ELASTICSEARCH_URL`, `ELASTICSEARCH_USERNAME/PASSWORD`, `ES_INDEX_NAME`, `ES_INDEX_SHARDS`, `ES_INDEX_REPLICAS` (1/0 here, 2/1 on a 2 data node cluster), `SEED_ON_STARTUP`, `REDIS_HOST/PORT/PASSWORD`, `RABBITMQ_HOST/PORT/USERNAME/PASSWORD/VHOST`, `FEED_ENABLED`, `FEED_QUEUE` |
| account-service | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `DB_POOL_SIZE` |
| checkout-service | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `DB_POOL_SIZE`, `SEARCH_SERVICE_URL`, `ACCOUNT_SERVICE_URL` |
| gateway | `SEARCH_SERVICE_URL`, `ACCOUNT_SERVICE_URL`, `CHECKOUT_SERVICE_URL`, `CORS_ALLOWED_ORIGINS` |
| web | `API_BASE_URL` (public address of the gateway) |

## Notes for the AWS step

- **Probes:** readiness of search-service depends on Elasticsearch only, account / checkout on the database only; a Redis or
  RabbitMQ outage never takes a pod out of rotation. Probes use port 8081; the ALB targets port 8080.
- **Shutdown:** graceful, 30 s. Use a short `preStop` sleep and `terminationGracePeriodSeconds` of about 60.
- **Read-only root filesystem:** the Java services need only `/tmp` (emptyDir). nginx needs `/tmp` and `/usr/share/nginx/html`
  (for `config.js`) writable; the image is already non-root (uid 101 / 1000).
- **Elasticsearch on ECK:** security and TLS are on there. The service takes `ELASTICSEARCH_USERNAME/PASSWORD`; for plain
  `http` inside the cluster disable the ECK self-signed certificate (`spec.http.tls.selfSignedCertificate.disabled: true`).
  Set `ES_INDEX_SHARDS=2` and `ES_INDEX_REPLICAS=1` **before** the first start (shard count is fixed at index creation).
- **Two pods starting together:** index creation and Flyway migrations are written to tolerate a concurrent start (an
  "already exists" answer counts as success, Flyway takes a database lock). Not tested yet: check it on the first 2-replica rollout.
- **Images for ECR:** tag with the commit SHA. Run `scripts/check-image-clean.ps1` on every image before pushing: it fails
  when an image contains a `certs/` folder or a proxy root certificate.
- **Not production-grade on purpose:** no authentication or authorization on the API, no TLS between services, plain passwords
  in environment variables locally. Add them as the real code arrives.

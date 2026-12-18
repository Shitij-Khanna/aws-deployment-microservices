# The Kubernetes setup, file by file

This document explains how the demo stack runs on Kubernetes: the building blocks, the folder layout, every manifest
in `k8s/`, the scripts, and how one request travels through the cluster. The same manifests run on the Kubernetes of
Docker Desktop (1 pod per service) and on AWS EKS (2 pods per service).

- [The building blocks](#the-building-blocks)
- [The overall picture](#the-overall-picture)
- [The folder layout: one base, two variations](#the-folder-layout-one-base-two-variations)
- [Base files](#base-files)
- [The local overlay](#overlayslocalkustomizationyaml-the-version-for-your-pc)
- [The AWS overlay](#overlaysawskustomizationyaml--pod-disruption-budgetsyaml)
- [Traefik, the local ingress controller](#local-addonstraefikyaml-the-ingress-controller-for-your-pc)
- [The scripts](#the-scripts)
- [One request, start to finish](#one-request-start-to-finish)
- [Lessons from the first deployment](#lessons-from-the-first-deployment)
- [Still to come for AWS](#still-to-come-for-aws)

## The building blocks

Kubernetes keeps containers running according to a description. You never say "start this container"; you write YAML
that says how things should be, and Kubernetes keeps making it so. If a container crashes, it starts it again. If you
ask for 2 copies, it keeps 2 running.

| Object | What it is | Rough docker-compose equivalent |
|---|---|---|
| **Pod** | One running container (sometimes a few that belong together). The smallest unit. | One container |
| **Deployment** | "Keep N identical pods of this image running." Replaces pods that die, swaps them one by one on an update. For services that store nothing themselves. | A service with `restart: always` and scaling |
| **StatefulSet** | Like a Deployment, but each pod has a fixed name (`postgres-0`) and its own disk that stays with it. For databases. | A service with a named volume |
| **Service** | A fixed internal name and address that forwards to the matching pods, wherever they run. | The service name on the compose network |
| **ConfigMap** | Non-secret settings (key=value) that a pod gets as environment variables. | `environment:` |
| **Secret** | The same, for passwords. Stored separately so access can be limited. | `.env` |
| **PersistentVolumeClaim (PVC)** | "I need a 1 GB disk." Kubernetes finds or creates one (locally a folder, on AWS an EBS disk). | `volumes:` |
| **Ingress** | Rules for traffic from outside: which hostname goes to which Service. A separate program, the *ingress controller*, carries them out. | `ports:` (but by hostname) |
| **Namespace** | A named box that keeps all of this together, so it can be deleted in one go. | The compose project name |

```mermaid
flowchart LR
    ING["Ingress<br/>(hostname rules)"] --> SVC["Service<br/>(fixed name)"]
    SVC --> P1["Pod"]
    SVC --> P2["Pod"]
    DEP["Deployment<br/>(keep N pods)"] -. creates and replaces .-> P1
    DEP -. creates and replaces .-> P2
    CM["ConfigMap"] -. env vars .-> P1
    SEC["Secret"] -. passwords .-> P1
    STS["StatefulSet"] -. creates .-> DB["Pod postgres-0"]
    PVC["PVC (disk)"] --- DB
```

## The overall picture

```mermaid
flowchart TB
    U["Browser / smoke test"] --> IC["Ingress controller<br/>local: Traefik on localhost:80<br/>AWS: Application Load Balancer"]

    subgraph NS["namespace demo"]
        IC -- "app.localhost / app.nl" --> WEB["Service web<br/>pods: nginx + React"]
        IC -- "api.app.localhost / api.app.nl" --> GW["Service gateway<br/>pods: Spring Cloud Gateway"]

        GW --> SS["Service search-service"]
        GW --> AS["Service account-service"]
        GW --> CS["Service checkout-service"]

        CS --> SS
        CS --> AS

        SS --> ES[("Elasticsearch<br/>ECK, demo-es-http")]
        SS --> RD[("Redis<br/>cache")]
        SS --> MQ[("RabbitMQ<br/>product feed")]
        AS --> PG[("Postgres<br/>db account")]
        CS --> PG2[("Postgres<br/>db checkout")]
    end
```

Postgres is one StatefulSet with two databases (`account` and `checkout`); it is drawn twice only for readability.

## The folder layout: one base, two variations

```
k8s/
  base/                 what is the same everywhere
  overlays/local/       the changes for your PC (1 pod per service, Traefik)
  overlays/aws/         the changes for AWS (2 pods per service, ALB, PodDisruptionBudgets)
  local-addons/         extra software only your PC needs (Traefik)
```

This is **Kustomize**, which is built into `kubectl`. The setup is written once in `base`, and each overlay only says
what is different. `kubectl apply -k k8s/overlays/local` means "take the base, apply the local changes, send the result
to the cluster". To see the combined result without applying it: `kubectl kustomize k8s/overlays/local`.

```mermaid
flowchart LR
    B["k8s/base<br/>all services, ConfigMaps,<br/>Ingress with placeholder hosts"]
    L["overlays/local<br/>local images, 1 replica,<br/>Traefik, *.localhost,<br/>Secret from secrets.env"]
    A["overlays/aws<br/>2 replicas, PDBs,<br/>ALB, app.nl hosts"]
    B --> L
    B --> A
    L -- "kubectl apply -k" --> K1["Docker Desktop Kubernetes"]
    A -- "kubectl apply -k" --> K2["AWS EKS"]
```

### Local and AWS side by side

| | Local (Docker Desktop) | AWS (EKS) |
|---|---|---|
| Pods per app service | 1 | 2, spread over the nodes |
| PodDisruptionBudgets | no | yes, `maxUnavailable: 1` |
| Ingress controller | Traefik (`local-addons/traefik.yaml`) | AWS Load Balancer Controller, an ALB |
| Hostnames | `app.localhost`, `api.app.localhost` | `app.nl`, `api.app.nl` (hosts file, placeholder domain) |
| Images | `testwebsite-lab/<service>:local`, built by docker-compose | ECR (to come) |
| Secret `app-secrets` | from git-ignored `secrets.env` | from AWS Secrets Manager via External Secrets Operator (to come) |
| Disks | Docker Desktop `hostpath` | EBS gp3 (to come) |

## Base files

### `k8s/base/kustomization.yaml`: the table of contents

1. **`namespace: demo`** puts everything in the namespace `demo`.
2. **`labels`** gives every object `app.kubernetes.io/part-of: aws-deployment-demo`, so they can be found together.
3. **`resources:`** lists the files of the base (namespace, Elasticsearch, Postgres, and so on).
4. **`configMapGenerator:`** creates one ConfigMap of settings per service, with the same variable names as in
   docker-compose. For example:
   - `search-service-config`: `ELASTICSEARCH_URL=http://demo-es-http:9200`, `REDIS_HOST=redis`, `RABBITMQ_HOST=rabbitmq`, ...
   - `checkout-service-config`: `DB_URL=jdbc:postgresql://postgres:5432/checkout`, `SEARCH_SERVICE_URL=http://search-service:8080`, ...

   Addresses are plain Service names like `redis` or `postgres`; inside the namespace, the cluster DNS resolves them to
   the right pods.

   Kustomize adds a short code to each ConfigMap name (for example `gateway-config-g24hh2g4gg`). When a setting changes,
   the name changes, so the pods that use it restart with the new value automatically.

   **No passwords go in here.** They come from the Secret `app-secrets`, which the overlays provide.

### `namespace.yaml`

Creates the namespace `demo`. That is why `k8s-local-down.ps1` can remove everything, disks included, with one
`kubectl delete namespace demo`.

### `elasticsearch.yaml`: Elasticsearch through the ECK operator

Running an Elasticsearch cluster by hand is complex (certificates, users, start order). Elastic's **ECK operator** is a
program in the cluster that does it for you: you describe *what* you want with the object type `kind: Elasticsearch`,
and the operator creates the pods, Services and Secrets.

```mermaid
flowchart LR
    Y["Elasticsearch 'demo'<br/>(elasticsearch.yaml)"] --> OP["ECK operator"]
    OP --> POD["Pod demo-es-default-0<br/>+ 2 GB disk"]
    OP --> SVC["Service demo-es-http:9200"]
    OP --> SEC["Secret demo-es-elastic-user<br/>(random password)"]
    SEC -. ELASTICSEARCH_PASSWORD .-> SS["search-service"]
    SS --> SVC
```

- **`version: 9.5.7`, `count: 1`**: one Elasticsearch node.
- **`http.tls.selfSignedCertificate.disabled: true`**: plain HTTP inside the cluster, so search-service does not need to
  trust ECK's own certificate. The traffic never leaves the cluster.
- **Login stays on.** ECK creates the user `elastic` with a random password in the Secret **`demo-es-elastic-user`**;
  search-service reads it from there. Nobody chooses or sees that password.
- **`node.store.allow_mmap: false`**: avoids the node-level setting `vm.max_map_count` that Elasticsearch normally
  needs. Fine for a small index.
- **`ES_JAVA_OPTS: -Xms512m -Xmx512m`** with a **memory limit of 1 Gi**: 512 MB heap in a 1 GB box.
- **`volumeClaimTemplates`**: a 2 GB disk for the data.

### `postgres.yaml`: the database (4 objects in one file)

1. **ConfigMap `postgres-init`**: a script that runs **only the first time**, when the data disk is empty. It creates
   the users `account` and `checkout`, each with its own database (the same script as in docker-compose). The Postgres
   image runs everything in `/docker-entrypoint-initdb.d`, where this ConfigMap is mounted.
2. **Service `postgres`** with `clusterIP: None` (headless): the name `postgres` points straight at the pod, the usual
   setup for a database with one fixed pod.
3. **StatefulSet `postgres`**: one pod, `postgres-0`.
   - **Passwords** from `app-secrets` (`POSTGRES_PASSWORD`, `ACCOUNT_DB_PASSWORD`, `CHECKOUT_DB_PASSWORD`).
   - **`PGDATA=/var/lib/postgresql/data/pgdata`**: data in a subfolder. A fresh AWS disk has a `lost+found` folder, and
     Postgres refuses to start in a folder that is not empty.
   - **`runAsUser: 70`, `fsGroup: 70`**: runs as the image's `postgres` user, not as root; `fsGroup` makes the disk
     writable for it.
   - **Probes** with `pg_isready`; **memory 256 Mi**, like docker-compose.
4. **`volumeClaimTemplates`**: a 1 GB disk that belongs to `postgres-0` and stays with it if the pod is replaced.

### `redis.yaml`: the cache

- A **Deployment**, not a StatefulSet: Redis is only a cache here, with no disk (`--save ''`, `--appendonly no`). If it
  restarts empty, the next requests fill it again.
- Start command as in compose: a password, a maximum of 128 MB, evict the least recently used keys when full.
- **`REDISCLI_AUTH`** holds the password too, so the probe `redis-cli ping` can log in.
- **`readOnlyRootFilesystem: true`** plus an `emptyDir` at `/data`: nothing writable except that temporary folder.
- **Service `redis`** on port 6379.

### `rabbitmq.yaml`: the message queue for the product feed

- A **StatefulSet** with a 1 GB disk, so queued messages survive a restart. RabbitMQ also names itself after its
  hostname, which a StatefulSet keeps fixed (`rabbitmq-0`).
- **User and password** from `app-secrets` (`RABBITMQ_USER`, `RABBITMQ_PASSWORD`).
- **Two ports**: 5672 for messages (AMQP, used by search-service) and 15672 for the management API, which the smoke test
  uses through `port-forward` to publish a test product.
- **Probes** with `rabbitmq-diagnostics -q ping`. It is slow, hence `timeoutSeconds: 10` and a liveness start delay of
  60 seconds.

### `search-service.yaml`: the template for the Java services

The most important file; account-service, checkout-service and gateway follow the same pattern.

**Service `search-service`**: port 8080, to the pods' port named `http`. Port 8081 (actuator) is deliberately **not** in
the Service: only Kubernetes' own probes reach it.

**Deployment `search-service`**, piece by piece:

```yaml
replicas: 1                       # locally 1; the aws overlay makes it 2
enableServiceLinks: false
```

**`enableServiceLinks: false`**: by default Kubernetes adds variables like `REDIS_PORT=tcp://10.x.x.x:6379` to every
pod, one set per Service. The app reads `REDIS_PORT` as a number and crashed. This switches that old behaviour off.

```yaml
terminationGracePeriodSeconds: 45
lifecycle.preStop: sleep 5
```

**Graceful shutdown**, when a pod is stopped (an update, a node going away):

```mermaid
sequenceDiagram
    participant K as Kubernetes
    participant S as Service / ingress
    participant P as Pod (Spring Boot)
    K->>S: remove pod from the Service endpoints
    K->>P: run preStop: sleep 5
    Note over S,P: the removal reaches every proxy,<br/>the pod still answers in the meantime
    K->>P: SIGTERM
    P->>P: finish open requests (up to 30 s, server.shutdown: graceful)
    P-->>K: exit
    Note over K,P: hard limit 45 s, then SIGKILL
```

```yaml
securityContext: runAsNonRoot, runAsUser: 100, seccompProfile: RuntimeDefault
container securityContext: allowPrivilegeEscalation: false, readOnlyRootFilesystem: true, drop ALL capabilities
```

**Security.** The container runs as user 100 (the `app` user of the Dockerfile), never as root. It cannot gain more
rights, cannot change its own files, and only `/tmp` is writable (`emptyDir`). Someone who broke into the app could do
very little inside the container.

```yaml
topologySpreadConstraints: maxSkew 1, topologyKey hostname, ScheduleAnyway
```

**Spreading the copies.** With 2 copies on AWS, Kubernetes tries to put them on **different nodes**, so one failing
node does not take out both. `ScheduleAnyway` makes it a preference, not a hard rule. Locally (one node, one copy) it
has no effect.

```yaml
envFrom: configMapRef search-service-config      # the normal settings
env: ELASTICSEARCH_PASSWORD from Secret demo-es-elastic-user
     REDIS_PASSWORD, RABBITMQ_USERNAME, RABBITMQ_PASSWORD from Secret app-secrets
```

**Settings and passwords** reach the app as environment variables with the same names as in docker-compose, so the app
needs no change.

```yaml
startupProbe:   /actuator/health/liveness   every 5 s, up to 36 times (3 minutes)
readinessProbe: /actuator/health/readiness  every 10 s
livenessProbe:  /actuator/health/liveness   every 10 s
```

**The three probes**, all on port 8081:

```mermaid
flowchart LR
    START(["Pod starts"]) --> SP{"startup probe<br/>finished starting?"}
    SP -- "no, retry every 5 s" --> SP
    SP -- "36 failures" --> RESTART["Pod restarted"]
    SP -- yes --> BOTH["readiness + liveness<br/>every 10 s"]
    BOTH --> RP{"readiness:<br/>can handle requests?"}
    BOTH --> LP{"liveness:<br/>still alive?"}
    RP -- no --> OUT["taken out of the Service<br/>(no traffic, no restart)"]
    RP -- yes --> IN["receives traffic"]
    LP -- no --> RESTART
```

| Probe | Question | When it fails |
|---|---|---|
| **startup** | "Have you finished starting?" | The other two wait. Java needs a while to start; without this, liveness would kill the pod mid-start. |
| **readiness** | "Can you handle requests right now?" | The pod is taken **out of the Service** (no traffic), but not restarted. |
| **liveness** | "Are you still alive?" | The pod is **restarted**. |

The app decides what "ready" means. For search-service it is "Elasticsearch is reachable", but *not* Redis or RabbitMQ,
because the app keeps working without those. A Redis outage never takes search out of service.

```yaml
resources: requests cpu 100m, memory 384Mi; limits memory 384Mi
```

**Resources.** *Requests* are what Kubernetes reserves on a node when it decides where the pod goes. *Limits* are the
hard maximum: above 384 MB the container is killed. The image sets `MaxRAMPercentage=70`, so the Java heap fits in 70%
of the limit. There is no CPU limit on purpose, so Java can use spare CPU during start-up.

**How the other three differ:**

| Service | Secrets it reads | Notes |
|---|---|---|
| account-service | `DB_PASSWORD` from `ACCOUNT_DB_PASSWORD` | Readiness depends on the database. |
| checkout-service | `DB_PASSWORD` from `CHECKOUT_DB_PASSWORD` | Its settings include the addresses of search and account. |
| gateway | none | Only the three service addresses and `CORS_ALLOWED_ORIGINS`. |

### `web.yaml`: the front end (nginx + React)

Built like search-service, with these differences:

- **Probes on `/healthz`** (port 8080): nginx has no actuator; `nginx.conf` has a `/healthz` that returns `ok`.
- **`API_BASE_URL`** comes from the ConfigMap `web-config`. At start-up a script writes it into `/config.js`, and the
  React app reads that file to know where the API is. That is how one image works locally (`http://api.app.localhost`)
  and on AWS (`http://api.app.nl`).
- **`readOnlyRootFilesystem: false`**, the one exception: that start script writes `config.js` into the site folder.
  The pod still runs as non-root (user 101) with all extra rights dropped.
- **64 Mi memory**: nginx needs very little.

### `ingress.yaml`: who gets which hostname

```yaml
rules:
  - host: app.example       -> Service web, port http
  - host: api.app.example   -> Service gateway, port http
```

The base uses **placeholders** (`app.example`) because the hostnames differ per environment; the overlays fill in the
real ones. An Ingress is only a set of rules. The **ingress controller** carries them out: Traefik locally, an ALB on
AWS. Which one applies is set by `ingressClassName`, which the overlays also add.

## `overlays/local/kustomization.yaml`: the version for your PC

Starts from `../../base` and changes:

1. **`namespace: demo`**, again: resources the overlay adds itself (the Secret) do not get the base's namespace.
2. **`images:`**: `image: search-service` becomes `testwebsite-lab/search-service:local`, the images docker-compose
   built. They are already on the PC, so nothing is downloaded.
3. **`configMapGenerator` with `behavior: merge`**: changes two settings of the base ConfigMaps,
   `CORS_ALLOWED_ORIGINS=http://app.localhost` and `API_BASE_URL=http://api.app.localhost`.
4. **`secretGenerator`**: creates the Secret `app-secrets` from `secrets.env`.
   - That file is git-ignored; the committed `secrets.env.example` holds the demo placeholder values.
   - **`disableNameSuffixHash: true`** keeps the name exactly `app-secrets`. With the automatic name code the password
     references in the base were not updated, and on AWS another program will write a Secret under this fixed name.
5. **`patches`**: on the Ingress, `ingressClassName: traefik` and the hosts `app.localhost` and `api.app.localhost`.
   Browsers send `*.localhost` to your own PC by themselves; no hosts-file entry is needed.

## `overlays/aws/kustomization.yaml` + `pod-disruption-budgets.yaml`

Also starts from the base. Changes:

1. **`replicas:`**: **2** copies of web, gateway, search, account and checkout. Postgres, Redis, RabbitMQ and
   Elasticsearch stay at 1: two copies of a database is a different setup (replication), not just a higher number.
2. **CORS and API address**: `http://app.nl` and `http://api.app.nl`.
3. **Ingress**: `ingressClassName: alb` with the `app.nl` hosts.
4. **`pod-disruption-budgets.yaml`**: one PodDisruptionBudget per service with `maxUnavailable: 1`. When a node is
   emptied on purpose (an upgrade, a node swap), Kubernetes may take down at most 1 of the 2 copies at a time, so the
   service never disappears. A node *crash* is covered by the spreading rule instead.

```mermaid
flowchart LR
    subgraph N1["node 1"]
        direction TB
        W1["web"]
        G1["gateway"]
        S1["search-service"]
        A1["account-service"]
        C1["checkout-service"]
    end
    subgraph N2["node 2"]
        direction TB
        W2["web"]
        G2["gateway"]
        S2["search-service"]
        A2["account-service"]
        C2["checkout-service"]
    end
    PDB["PodDisruptionBudget<br/>maxUnavailable: 1 per service"] -.-> N1
    PDB -.-> N2
```

The data services (Elasticsearch, Postgres, Redis, RabbitMQ) run once, on whichever node has room.

## `local-addons/traefik.yaml`: the ingress controller for your PC

Traefik is a small proxy that reads the Ingress rules and routes traffic. It is only for local use; AWS uses its own
load balancer. Normally it is installed with Helm; here it is plain manifests:

- **Namespace `traefik`** and a **ServiceAccount** (Traefik's identity in the cluster).
- **ClusterRole + ClusterRoleBinding**: Traefik may *read* Ingresses, IngressClasses, Services, endpoints and Secrets,
  and only *write* the status of an Ingress. Nothing more.
- **IngressClass `traefik`**: the name the local overlay refers to.
- **Deployment**: Traefik listens in the pod on port 8000, reads only Ingresses of class `traefik`, and has a `/ping`
  health check. Non-root and read-only.
- **Service of type `LoadBalancer`** on port 80. On Docker Desktop that means "available on `localhost:80`"; on AWS the
  same type would create a load balancer.

## The scripts

### `scripts/k8s-local-up.ps1`

```mermaid
flowchart TB
    A["Check: context docker-desktop exists,<br/>the 5 images are built"] --> B["secrets.env missing?<br/>copy secrets.env.example"]
    B --> C["Install ECK operator 3.6.0<br/>(official manifests), wait"]
    C --> D["Install Traefik<br/>(local-addons/traefik.yaml), wait"]
    D --> E["kubectl apply -k k8s/overlays/local"]
    E --> F["Wait: Elasticsearch Ready"]
    F --> G["Wait: Postgres, RabbitMQ"]
    G --> H["Wait: the app Deployments"]
    H --> I["Print the addresses<br/>and the smoke-test command"]
```

The order matters little for correctness: pods whose dependencies are not ready yet are simply not marked ready, and the
apps retry their connections (account-service restarted twice in the first test while Postgres was still starting). The
script just waits until everything is green.

### `scripts/k8s-local-down.ps1`

`kubectl delete namespace demo` removes the stack including the disks. With `-All` it also removes Traefik and the ECK
operator.

## One request, start to finish

A search for "harbour" at http://app.localhost:

```mermaid
sequenceDiagram
    actor B as Browser
    participant T as Traefik
    participant W as web (nginx)
    participant G as gateway
    participant S as search-service
    participant R as Redis
    participant E as Elasticsearch

    B->>T: GET app.localhost/
    T->>W: host app.localhost -> Service web
    W-->>B: React app + config.js (API at api.app.localhost)

    B->>T: OPTIONS api.app.localhost/api/products (CORS preflight)
    T->>G: host api.app.localhost -> Service gateway
    G-->>B: 200, origin http://app.localhost allowed

    B->>T: GET api.app.localhost/api/products?q=harbour
    T->>G: Service gateway
    G->>S: /api/products/** -> http://search-service:8080
    S->>E: search, user elastic (password from ECK Secret)
    E-->>S: hits
    S-->>B: results (through gateway and Traefik)

    B->>G: GET /api/products/{id} (open a product)
    G->>S: forward
    S->>R: cached?
    alt cache hit
        R-->>S: product
    else cache miss
        S->>E: get product
        S->>R: store
    end
    S-->>B: product detail
```

## Lessons from the first deployment

Two bugs came up during the first local deployment; both are fixed in the manifests.

| Symptom | Cause | Fix |
|---|---|---|
| `CreateContainerConfigError: secret "app-secrets" not found` | The Secret generated in the overlay landed in namespace `default`: the base's `namespace:` does not apply to resources an overlay adds. | `namespace: demo` in both overlays as well. |
| search-service in CrashLoopBackOff: `Failed to bind properties under 'spring.data.redis.port' ... tcp://10.x.x.x:6379` | Kubernetes service links inject `REDIS_PORT=tcp://...` into every pod, which overrides the app's `REDIS_PORT`. | `enableServiceLinks: false` on the app pods. |

Also tested: 2 copies of search, account and checkout starting at the same time on empty data. One search pod created the
index and the other found it; Flyway migrated once and the other pod saw "up to date"; no restarts.

## Still to come for AWS

- Image names in ECR, AWS's image registry (images checked with `scripts/check-image-clean.ps1` before each push).
- ALB annotations on the Ingress (internet-facing, target type ip).
- An ExternalSecret that fills `app-secrets` from one JSON secret in AWS Secrets Manager.
- A gp3 StorageClass for the EBS disks.
- The EKS cluster itself (eu-west-1, 2× t3.medium) with the AWS Load Balancer Controller, External Secrets Operator,
  EBS CSI driver and ECK.

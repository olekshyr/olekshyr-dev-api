# Deploying the API

The API ships as a Docker image (`Dockerfile` in the repo root) and runs with the
`prod` profile, which the image turns on. Every connection and secret comes from env
vars, so the same image runs on any container host with any managed Postgres and
Redis: for example Railway with its own databases, or Render with Neon Postgres and
Upstash Redis.

## What the app needs

| Env var | Required | Value |
|---|---|---|
| `SPRING_DATASOURCE_URL` | yes | JDBC URL: `jdbc:postgresql://HOST:PORT/DB`. Add `?sslmode=require` when the database needs TLS (Neon does). |
| `SPRING_DATASOURCE_USERNAME` | yes | Database user |
| `SPRING_DATASOURCE_PASSWORD` | yes | Database password |
| `SPRING_DATA_REDIS_URL` | yes | `redis://USER:PASSWORD@HOST:PORT`, or `rediss://...` for TLS (Upstash). The `rediss` scheme turns TLS on by itself. |
| `PUBLIC_API_KEY` | yes | Key for the public routes. Generate with `openssl rand -base64 32`. |
| `ADMIN_API_KEY` | yes | Key for `/api/v1/admin/**`, generated the same way and different from the public one |
| `PORT` | no | Railway and Render set it themselves; the app falls back to `8080` |
| `OTLP_*_ENDPOINT`, `TRACING_SAMPLING_RATE` | no | Telemetry export, as in the README. Nothing is exported when unset. |

Postgres hosts usually give a `postgres://user:password@host:port/db` URL. Spring needs
the JDBC form instead, so split it: host, port and database go into
`SPRING_DATASOURCE_URL`, user and password into their own variables.

Flyway applies the migrations on startup, so the first boot creates the schema.
Redis is a cache only: if it is down, reads fall back to Postgres (D25), so it does not
need backups.

## Health check

Point the host's health check at **`/actuator/health/readiness`**. It needs no key and
returns 200 once the app has started and the database answers. Redis is left out on
purpose, so a Redis outage doesn't take the API down. `/actuator/health/liveness` is
there too. No other actuator endpoint is exposed.

Allow a generous timeout for the first deploy (Railway's default of 300 seconds is
fine), because the JVM starts and Flyway migrates before the check passes.

## Railway

1. Create a project and add a service from the GitHub repo. Railway finds the
   `Dockerfile` and builds it.
2. Add a **PostgreSQL** and a **Redis** service to the same project.
3. In the API service's **Variables**, reference the database services (rename
   `Postgres` and `Redis` if your services are named differently):

   ```
   SPRING_DATASOURCE_URL=jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}
   SPRING_DATASOURCE_USERNAME=${{Postgres.PGUSER}}
   SPRING_DATASOURCE_PASSWORD=${{Postgres.PGPASSWORD}}
   SPRING_DATA_REDIS_URL=${{Redis.REDIS_URL}}
   PUBLIC_API_KEY=...
   ADMIN_API_KEY=...
   ```

   These resolve to private hostnames, so database traffic stays inside the project.
4. In **Settings**, set the health check path to `/actuator/health/readiness`, and
   under **Networking** generate a public domain for the API.

## Render with Neon and Upstash

1. Create a Neon project and copy its connection details. Build
   `jdbc:postgresql://HOST/DB?sslmode=require` and take the user and password from the
   same screen.
2. Create an Upstash Redis database and copy its `rediss://` URL.
3. On Render, create a **Web Service** from the GitHub repo with the Docker runtime,
   set the env vars above, and set the health check path to
   `/actuator/health/readiness`.

On a free plan the service may sleep when idle, so the first request after a pause
waits for the JVM to start.

## Frontend on Vercel

The browser never calls the API: only the Next.js server does, with the key in a
header. So the API needs **no CORS setup**, and the key must stay out of the browser
bundle. In the Vercel project, set server-only env vars (no `NEXT_PUBLIC_` prefix):

| Env var | Value |
|---|---|
| `API_BASE_URL` | The API's public URL, e.g. `https://<service>.up.railway.app` |
| `PUBLIC_API_KEY` | The same public key as on the API |

The admin key is only needed once the `/admin` UI exists, and then only on the server
as well.

## Checking a deploy

```bash
curl -i https://API_HOST/actuator/health/readiness
curl -H "X-API-Key: $PUBLIC_API_KEY" -H "Accept-Language: en" \
  https://API_HOST/api/v1/posts
```

The first should answer `200` with `{"status":"UP"}`, and the second a page of posts
(empty until something is published).

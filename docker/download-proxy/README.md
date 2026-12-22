# Download proxy

An nginx image for a proxy with download token, see [docs/download-proxy.md](../../docs/download-proxy.md).
For each download it asks the resolve servlet of the application with `auth_request` and streams the file from the
store, so the data does not pass the application server.

## Start with Docker Compose
1. Create a key and configure it with the proxy in the application, see
   [Keys](../../docs/download-proxy.md#keys):
   ```
   openssl rand -hex 32 > resolve-key
   chmod 600 resolve-key
   ```
   ```
   MCR.ExternalStore.ResolveServlet.Disabled=false
   MCR.ExternalStore.DownloadProxy.gateway.Url=https://repository.example.org/esd
   MCR.ExternalStore.DownloadProxy.gateway.Endpoint=https://s3.example.org
   MCR.ExternalStore.DownloadProxy.gateway.DownloadToken=true
   MCR.ExternalStore.DownloadProxy.gateway.ResolveKey=<content of resolve-key>
   ```
2. Copy `.env.example` to `.env` and adjust it.
3. Build and start the proxy:
   ```
   docker compose up -d --build
   curl -s http://127.0.0.1:8090/healthz
   ```

`.env` and `resolve-key` are ignored by git.

## Variables

| Variable | Description |
|----------|-------------|
| `RESOLVE_URL` | url of the resolve servlet with the id of the proxy, required |
| `ALLOWED_UPSTREAM` | endpoint of the stores, only presigned urls starting with it are requested, required |
| `REAL_IP_FROM` | addresses of the proxies in front of it, separated by comma, whose `X-Forwarded-For` is used for the limits, required |
| `STATIC_HOSTS` | hosts of `RESOLVE_URL` and `ALLOWED_UPSTREAM` with a fixed address, e.g. `s3.example.org=192.0.2.10`, separated by comma, see [Limitations](#limitations) |
| `RESOLVE_KEY_FILE` | file with the key for the resolve servlet, without it the application has to allow the proxy without key |
| `RESOLVER` | name servers for the hosts of `RESOLVE_URL` and `ALLOWED_UPSTREAM`, default from `/etc/resolv.conf`, without IPv6 addresses (`ipv6=off`) if the container has no IPv6 address |
| `TRUSTED_CERTIFICATE` | certificates to verify `RESOLVE_URL` and the endpoint, default the system certificates, another file has to be mounted into the container |
| `LISTEN_PORT` | port in the container, default `8080`, not set by `compose.yaml` |
| `REQUEST_RATE`, `REQUEST_BURST` | requests per client, default `20r/s` with a burst of `100` |
| `CONNECTION_LIMIT` | connections per client, default `20` |

The container does not start with missing or invalid variables. In `compose.yaml`, the key is a secret mounted at
`/run/secrets/resolve-key`, the port is published on `PROXY_PORT` (default `127.0.0.1:8090`), and the network has
the fixed gateway `172.30.0.1`, which is the address of a web server on the host in front of the proxy. The other
variables except `LISTEN_PORT` are read from `.env`.

`compose.yaml` always requires the key: the application server is reached via the network, so it does not only
listen on the local host, which is the condition for a proxy without key. To run without key anyway, reset the
secret in `compose.override.yaml` (Docker Compose 2.24 or later):
```yaml
services:
  download-proxy:
    environment:
      RESOLVE_KEY_FILE: ""
    secrets: !reset []
```

## Web server in front
The image serves HTTP, TLS has to be terminated in front of it, and the url of the proxy must be the root of its host
or the prefix must be removed in front of it. With Apache on the host of the application, the proxy can be served
under `/esd/`, and the resolve servlet is blocked for everybody else:
```
<Location /esd/>
    ProxyPass http://127.0.0.1:8090/ nocanon timeout=600
    ProxyPassReverse http://127.0.0.1:8090/
</Location>
<Location /external-store-resolve/>
    Require all denied
</Location>
```
`nocanon` is required, otherwise Apache changes the encoding of the path and the proxy rejects it. Because the web
server blocks the resolve servlet, `RESOLVE_URL` has to point to the application server directly, e.g.
`http://172.30.0.1:8080/external-store-resolve/gateway` if it runs on the host and listens on the gateway of the
network. If the application runs in Docker, see [Application in Docker](#application-in-docker).

## Application in Docker
If the application runs in a container on the same host, the proxy reaches it in the network of that container. Add
the network in `compose.override.yaml`, which Docker Compose reads together with `compose.yaml`:
```yaml
services:
  download-proxy:
    networks:
      download-proxy:
        gw_priority: 1
      application:
networks:
  application:
    name: repository_default
    external: true
```
`gw_priority` (Docker 28 and Docker Compose 2.33.1 or later) keeps `172.30.0.1` as the address of the web server on the
host. Without it, Docker publishes the port in the network whose name comes first in the alphabet: if this is the
network of the application, `REAL_IP_FROM` does not match and all clients share the limits. With older versions, add
the gateway of that network to `REAL_IP_FROM`.

`RESOLVE_URL` then points to the container, e.g. `http://repository-app:8080/external-store-resolve/gateway`. This also
works with rootless Docker, where the gateway of the network is no address of the host. The names of the network and
the container are shown by `docker network ls` and `docker ps`.

## Behavior
- Only `GET` and `HEAD` are forwarded, the store is always asked with `GET`, and only paths of the form
  `/<derid>/<path>?token=<token>`. `.` and `..` segments, `;` and encoded semicolons, dots, slashes and backslashes are
  rejected before the resolve servlet is asked, so files whose name contains `;` or `\` cannot be downloaded through
  the proxy.
- Only presigned urls of `ALLOWED_UPSTREAM` are requested, other urls end in `403`.
- `Range` is forwarded to the store.
- `Content-Disposition` from the resolve servlet, `Content-Security-Policy: sandbox; default-src 'none'` and
  `X-Content-Type-Options: nosniff` are set.
- Error responses of the store are replaced: `404`, `412`, `416` and `429` keep their status, `410` becomes `404`,
  `400`, `401`, `402`, `403`, `405` and `413` become `403`, redirects and other errors become `502`. Cookies and the
  known `x-amz-*` headers are hidden, user metadata (`x-amz-meta-*`) is still forwarded.
- `limit_req` and `limit_conn` per client, `429` when exceeded.
- The access log contains the path, but not the token. Rejections by `limit_req` and `limit_conn` are not logged, but
  errors, e.g. a store or resolve servlet which cannot be reached, are logged with the request line and thus the
  token, which is only valid for one file and a short time. The id of a request is sent as `X-Request-Id` to the resolve
  servlet.
- TLS connections to `RESOLVE_URL` and the store are verified.
- `/healthz` answers `200` for monitoring.

## Limitations
nginx resolves the hosts of `RESOLVE_URL` and of the presigned urls with `RESOLVER` and ignores `/etc/hosts` and
`extra_hosts`. A host which is only known by a static host entry has to be set in `STATIC_HOSTS`, e.g.
`STATIC_HOSTS=s3.example.org=192.0.2.10`. This only works if its url has no port: nginx uses the fixed address only
for urls without port, and port `443` for `https`, `80` for `http`. The certificate is still verified for the host.

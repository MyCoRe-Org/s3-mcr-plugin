# Proxy with download token

A proxy with download token streams the files of stores itself and asks the application for each request, so the
permissions stay in the application and the data does not pass the application server.

The proxy gets download urls like the proxy servlet with download token: the path of the file and a token, which is
only valid for this proxy. For each request, the proxy asks the resolve servlet of the plugin under
`external-store-resolve/<id>/<derid>/<path>?token=<token>`. It answers `204` with the presigned url of the file, valid
for 5 minutes, in `X-Download-Url` and the content disposition in `X-Content-Disposition`, or `403`.

## Configuration
```
MCR.ExternalStore.DownloadProxy.gateway.Url=https://download.example.org
MCR.ExternalStore.DownloadProxy.gateway.Endpoint=https://s3.example.org
MCR.ExternalStore.DownloadProxy.gateway.DownloadToken=true
```
The endpoint binds the proxy to the endpoint of its stores, see
[Configure further proxies](../README.md#configure-further-proxies).

## Keys
The resolve servlet hands out presigned urls, so only the proxy may ask it: the proxy has to send one of its keys,
separated by comma for a rotation, in `X-ExternalStore-Resolve-Key`. Without endpoint or key, a proxy with download
token is not available. Restrict the resolve servlet in front of the application to the proxy as well, e.g. by its ip
address.
```
MCR.ExternalStore.DownloadProxy.gateway.ResolveKey=<key>
```
A key is a random value of at least 32 bytes, hex encoded, so it contains no comma or other special characters:
```
openssl rand -hex 32
```
Use one key per proxy and environment, keep it with the other secrets of the application and store it as a file
readable only by the proxy, not in an environment variable. The key is sent with every request, so the proxy has to
ask the resolve servlet via HTTPS unless both run on the same host.
To rotate a key, add the new key (`ResolveKey=<old>,<new>`) and restart the application, switch the proxy to the new
key, then remove the old key and restart the application again.

A proxy can do without key only if nothing else can reach the resolve servlet, e.g. the proxy runs on the host of the
application, the application server only listens on the local host and the web server blocks
`external-store-resolve/`. Then the key can be omitted explicitly:
```
MCR.ExternalStore.DownloadProxy.gateway.ResolveKey.Required=false
```

## Operation
Rate limits and bot protection in front of the application must not apply to the requests of the proxy, all of them
come from its ip address. This includes filters in the application, e.g. the MyCoRe WAF plugin, which has to allow
the resolve servlet:
```
MCR.WAF.AllowedPaths=%MCR.WAF.AllowedPaths%,/external-store-resolve/.*
```
The resolve servlet answers rejected requests without body, so they cause no error page.
Downloads through the proxy do not appear in the access log of the application.

## Requirements for a proxy
A proxy with download token, e.g. nginx with `auth_request`, has to:
- accept only `GET` and optionally `HEAD` requests, but always ask the store with `GET`, because the presigned urls
  are signed for it
- forward only requests whose path has the form `/<derid>/<path>` of the download urls and reject `.` and `..`
  segments, `;` and encoded semicolons, dots, slashes and backslashes, before it asks the resolve servlet: it forwards
  the path to the application server, which would otherwise normalize it out of `external-store-resolve/`
- ask the resolve servlet with its key and the path and query of the request, without body, cookies and `Range`, and
  only stream the file for `204`
- only request presigned urls which start with the endpoint of its stores
- forward `Range` to the store, set `Content-Disposition` from `X-Content-Disposition` and, if it serves the files on
  the host of the application, `Content-Security-Policy: sandbox; default-src 'none'` and
  `X-Content-Type-Options: nosniff`
- hide the error responses, cookies and `x-amz-*` headers of the store, so the bucket and the keys are not shown
- not log the token in its access log; it can send an id of the request in `X-Request-Id`, which the resolve servlet
  logs for rejected and failed requests

The plugin provides such a proxy as nginx image with Docker Compose in
[docker/download-proxy](../docker/download-proxy/README.md).

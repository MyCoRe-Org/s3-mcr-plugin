# Plugin
This plugin provides an additional file view to view buckets stored in an external store.
It also adds some rest endpoint and makes it possible to link buckets to MODS objects.
An external store provides information about files and also allows to download them.
To ensure integrity, information for all files in the external store is stored in a derivate.
After integration, it is no longer necessary to communicate with the store for file information, as the information is provided via a local index.
It is currently possible to integrate an s3 buckets as external stores.
In addition, archives can be resolved to provide information about the files. It may also be possible to download files directly from archives.

## Configuration

The plugin comes preconfigured with the following properties. 
```
MCR.Crypt.Cipher.external-store-settings.class=org.mycore.crypt.MCRAESCipher
MCR.Crypt.Cipher.external-store-settings.KeyFile=%MCR.datadir%/external_store_settings.key
MCR.Crypt.Cipher.external-store-settings.EnableACL=false

MCR.ExternalStore.Service.StoreProviderSettings.Cipher=external-store-settings
MCR.ExternalStore.Service.ResolveArchives=true

MCR.ExternalStore.s3.Provider.Class=org.mycore.externalstore.s3.MCRExternalStoreS3Provider
MCR.ExternalStore.s3.Settings.Class=org.mycore.externalstore.rest.dto.MCRExternalStoreS3SettingsDto

MCR.ExternalStore.MaxDownloadSize=1000000
MCR.ExternalStore.DownloadUrl.Validity=PT1H

MCR.ExternalStore.InfoIndex.Class=org.mycore.externalstore.index.db.MCRExternalStoreDbStoreInfoIndex

MCR.ExternalStore.ArchiveResolver.zip.Download=true
MCR.ExternalStore.ArchiveResolver.tar.Download=false

MCR.ExternalStore.ProxyServlet.Disabled=true
MCR.ExternalStore.ProxyServlet.Url=%MCR.baseurl%/esp
```
### Create key file
You need to create the external-store-settings key with the CLI command:
```
generate keyfile for cipher external-store-settings
```
### Embed
If you are using a MIR you will get a preconfigured metadata-page id which you can insert e.g.
```
MIR.Layout.Start=mir-abstract-badges,mir-workflow,mir-abstract-title,mir-abstract-plus,toc,mir-file-upload,mir-viewer,mir-player,mir-extended-file-browser,mir-collapse-files,mir-metadata
```
If not you can take a look at the file **src/main/resources/xsl/metadata/extended-file-browser.xsl** to see how it is done.


### Derivate types
A store is a derivate with the derivate type `derivate_types:external_store`, which has to be added to the derivate_types classification.
The type of the store, e.g. `s3`, is part of its settings.
Stores created before have the derivate type `derivate_types:external_store_<type>`, e.g. `derivate_types:external_store_s3`.
They are still supported, so keep these categories as long as such stores exist.

### Permissions
Creating a store and managing its settings and download proxy need the privilege `manage-external-stores`.
Without a rule for it, only the superuser has the privilege.
With the default access system of MIR, it can be granted to editors and administrators, e.g. by loading this
permission with the command `load permissions data from file {0}`:
```xml
<mcrpermissions>
  <mcrpermission name="manage-external-stores" description="Manage external stores" ruledescription="editor and administrator">
    <condition format="xml">
      <boolean operator="or">
        <condition value="admin" operator="=" field="group" />
        <condition value="editor" operator="=" field="group" />
      </boolean>
    </condition>
  </mcrpermission>
</mcrpermissions>
```
With `MCRFactsAccessSystem`, add a rule for the action `manage-external-stores` instead.

Besides the privilege, creating a store needs the permissions to write the object and to create a derivate.
Managing a store needs the permission to write its derivate.
Reading a store and downloading its files need the permission to read its derivate,
deleting a store needs the permission to delete its derivate.

## How are settings and information saved?
The relevant data is stored in associated derivate.
Sensitive information, such as settings for communication with the provider of the store, is stored in encrypted form in provider_settings.json.
Information about the files is stored in files.json.
Information about archives is stored separately in archives.json because it depends on the configuration of the resolvers.

## Download
Before a download, the integrity is checked and a download URL is generated.
In the case of S3, this is a presigned url.
The validity of a download url is set as ISO-8601 duration and only has to cover the start of a download:
```
MCR.ExternalStore.DownloadUrl.Validity=PT1H
```
For S3, the validity must not exceed 7 days (`P7D`), the maximum of presigned urls with signature version 4.
This is checked at startup.
It is possible that the provider endpoint cannot be reached publicly.
In this case, a store can use a download proxy, download urls are adapted accordingly and routed through the proxy.
The download proxies are configured by the application, a store can only use one of them.
A proxy has to be trusted, because it serves the files and is not checked by the integrity check.

### Activate proxy servlet
The proxy servlet of the plugin is available as download proxy `internal`.
It is deactivated by default and can be activated as follows.
Alternatively, the path can also be adapted.
```
MCR.ExternalStore.ProxyServlet.Disabled=false
MCR.ExternalStore.ProxyServlet.Url=%MCR.baseurl%/esp
```
By default, the REST API hands out urls of the proxy servlet with the query of the presigned url.
The query contains the access key and the signature of the store, but not the secret key.
Optionally, the REST API hands out a short-lived token for the file instead:
```
MCR.ExternalStore.ProxyServlet.DownloadToken=true
```
The token is signed with the JSON Web Token secret of the application and valid as long as a download url.
The presigned url is created by the proxy servlet and never leaves the server, so the endpoint, the bucket, the access
key and the signature of the store are not handed out.
Urls handed out before the setting is changed stop working.
The proxy servlet only forwards `GET` requests for a downloadable file of a store that uses `internal`, with the query
of its download url or a valid token for this file.
Other requests are rejected, so the servlet cannot be used to reach other resources of an endpoint.
Further download proxies and stores without download proxy get the presigned url, because it is forwarded to or
requested from the endpoint.
The headers `Authorization` and `Cookie` are not forwarded, credentials for the application do not reach the store.
The ip address of the client is not forwarded either, there is no `X-Forwarded-For` header.
Files are served as sandboxed attachments (`Content-Disposition: attachment`, `Content-Security-Policy: sandbox`,
`X-Content-Type-Options: nosniff`), so content of a store cannot run scripts in the context of the application.
Only response headers describing the file are forwarded (`Content-Type`, `Content-Length`, `Content-Range`,
`Content-Encoding`, `Accept-Ranges`, `ETag`, `Last-Modified`, `Cache-Control`, `Expires`), a store cannot set other
headers like `Strict-Transport-Security` or `Set-Cookie` for the application.
Redirects of a store are not forwarded, the proxy servlet answers them with `502 Bad Gateway`.

Downloads with tools like curl have no session of the application.
A bot protection in front of the application, such as the
[MyCoRe WAF plugin](https://github.com/MyCoRe-Org/mycore-waf-plugin), has to let the path of the proxy servlet pass,
otherwise these downloads receive its challenge page instead of the file:
```
MCR.WAF.AllowedPaths=%MCR.WAF.AllowedPaths%,/esp/.*
```

### Restrict endpoints
When a store is created or its settings are replaced, the application connects to the given endpoint.
The endpoints of S3 stores can be restricted, so that the application does not connect to other hosts, e.g. in the
internal network. By default, any endpoint is allowed.
```
MCR.ExternalStore.s3.AllowedEndpoints=https://s3.example.org,minio.example.org:9000
```
An endpoint with protocol only allows this protocol, an endpoint without protocol allows `http` and `https`.
The property applies to all stores with the S3 provider.
Existing stores keep working until their settings are replaced.
The integrity check compares the indexed ETags with the ETags the endpoint reports.
A user who can edit a store can replace its settings, so without restricted endpoints, the store could be moved to an
endpoint which reports the indexed ETags for other content.

### Configure further proxies
Further download proxies are configured by id, the proxy has to forward the path and query of a download url to the
endpoint of the store. The ids `internal` and `custom` are reserved.
Such a proxy forwards to one endpoint, so it only works for stores of this endpoint.
Otherwise, the signature of the download url does not match and the download fails.
```
MCR.ExternalStore.DownloadProxy.campus.Url=https://proxy.example.org/s3
```
Stores which were created with the former settings `useDownloadProxy` and `customDownloadProxyUrl` keep working.
They use `internal`, or `custom` with an individual proxy url, which cannot be set anymore.

An endpoint binds a proxy to the endpoint of its stores: a download url is only routed through the proxy if it starts
with the endpoint, for stores with virtual-hosted-style access this is the host of the bucket. The proxy cannot be set
for a store of another endpoint. If the endpoint changes afterwards, the download urls of the store get `503`.
```
MCR.ExternalStore.DownloadProxy.campus.Endpoint=https://s3.example.org
```

### Stream through a proxy with download token
The proxy servlet streams every download through the application server. A proxy with download token, e.g. nginx with
`auth_request`, streams the files itself and asks the application for each request, so the permissions stay in the
application and the data does not pass the application server. It needs an endpoint and a key:
```
MCR.ExternalStore.DownloadProxy.gateway.Url=https://download.example.org
MCR.ExternalStore.DownloadProxy.gateway.Endpoint=https://s3.example.org
MCR.ExternalStore.DownloadProxy.gateway.DownloadToken=true
MCR.ExternalStore.DownloadProxy.gateway.ResolveKey=<key>
```
The interface for such a proxy, the keys and what a proxy has to do are described in
[docs/download-proxy.md](docs/download-proxy.md).


## REST API
A store is a derivate of an object, it is managed in the REST API v2 under
`api/v2/objects/{mcrid}/derivates/{derid}/external`.
Stores are created under `api/v2/objects/{mcrid}/external`, the download proxies are listed under
`api/v2/external/download-proxies`.
Stores are found like any other derivate, `GET api/v2/objects/{mcrid}/derivates` lists the derivates with their
derivate types. Clients may cache this list for up to one day (`Cache-Control: max-age=86400`), so a new or deleted
store may only appear later; `GET .../derivates/{derid}/external` returns `404` if the derivate is no store (anymore).
Stores are deleted like any other derivate by `DELETE api/v2/objects/{mcrid}/derivates/{derid}`.

Besides the permissions on object and derivate, the REST API checks the rules of `restapi:/` and of the ACL ids
`restapi:/objects/{mcrid}/external`, `restapi:/objects/{mcrid}/derivates/{derid}/external` and
`restapi:/external/download-proxies`, which are used literally. Rules for `restapi:/objects` do not apply.

| Method | Path                                                   | Description                                                          |
|--------|--------------------------------------------------------|----------------------------------------------------------------------|
| `POST` | `/objects/{mcrid}/external`                            | creates a store as new derivate, responds with `201` and its location |
| `GET`  | `/external/download-proxies`                           | lists the download proxies the stores can use                        |
| `GET`  | `/objects/{mcrid}/derivates/{derid}/external`          | returns the type, the status of the index and the download proxy     |
| `POST` | `.../external/archives`                                | resolves the archives again by a job, responds with `202`            |
| `GET`  | `/objects/{mcrid}/derivates/{derid}/external/settings` | returns the settings without secrets                                 |
| `PUT`  | `/objects/{mcrid}/derivates/{derid}/external/settings` | replaces the settings, the file infos are kept                       |
| `GET`  | `.../external/download-proxy`                          | returns the download proxy                                           |
| `PUT`  | `.../external/download-proxy`                          | sets the download proxy, `{"id": null}` disables it                  |
| `GET`  | `.../external/contents/{path}`                         | lists a directory or archive, redirects to the download url          |
| `GET`  | `.../external/download-url/{path}`                     | returns the download url of a file as JSON                           |

When a store is created, the connection to the store is tested before the derivate is created.
If the settings are invalid or the store is not available with them, nothing is created.
The derivate is created with the derivate type `external_store` and with the optional `title`,
which needs the permissions to create a derivate of the object.
If the settings cannot be saved or the job cannot be added afterwards, the derivate is deleted again as `MCRJANITOR`,
so the user does not need the permission to delete it.

The file infos of a store are created by a job after the store is created.
The `indexStatus` of a store is `PENDING` while the job is running or will be retried, `FAILED` if it failed finally and `READY` otherwise.
While a store is pending, its listing may be empty or outdated.
The settings can only be replaced if the store is ready, otherwise the request is rejected with `409`.
The file infos are not changed afterwards, they ensure the integrity of the files.
The `etag` of a file is the ETag the store reported when the file infos were created.
It only serves to detect changed files and is not a checksum to verify downloads, e.g. the ETag of a multipart upload in S3 is not the MD5 of the file.
A failed store can be deleted and created again.

Archives are resolved by a job of their own after the file infos have been created, so the other files can already be listed and downloaded.
Its status is returned as `archiveIndexStatus` like the `indexStatus`.
The entries of the archives are replaced when the job has finished.
Users who can manage the store can start the job again with `archives`, e.g. after `MCR.ExternalStore.Service.ResolveArchives.MaxFileSize` has been changed.
While the archives are resolved, the settings cannot be replaced and the job cannot be started again.
If the job has been started twice anyway, the newer job is skipped.
An archive that cannot be read and an entry whose path exists already are skipped with a warning in the log, the other archives are resolved nevertheless.

The settings are read and written in the same form, which is described per store type by
`MCR.ExternalStore.<type>.Settings.Class`. Unknown settings are rejected with `400`.
Secrets like the `secretKey` of S3 can only be written, the settings of a store are returned without them.
When the settings are replaced, all settings including the secrets have to be sent, like when a store is created.
The settings and the download proxy are only returned to users who can manage the store.
The download proxy is not part of the settings, it is kept when the settings are replaced.
It can be set as `downloadProxy` when a store is created or later without the settings by `download-proxy`.
The available proxies are listed by `download-proxies` for users with the privilege `manage-external-stores`.

Like the derivate contents of the REST API, `contents` lists directories as JSON and serves files:
the client is redirected (`303`) to the download url of the file.
Archives are listed if JSON is the preferred media type in the `Accept` header, otherwise they are downloaded.
Before a download, the file is compared with the indexed file. If it differs, the download is rejected with `409` and the file has to be restored in the store.
Files larger than `MCR.ExternalStore.MaxDownloadSize` are rejected with `403`.
Listings are ordered by name and paged with the query parameters `offset` and `limit`, the total count is returned in the header `X-Total-Count`.

The `message` and `detail` of an error are also returned in the headers `X-Error-Message` and `X-Error-Detail`.
If a store is not available with the given settings, the reason is not returned, but logged.
Otherwise, the connection test could be used to probe hosts, e.g. in the internal network.

### Examples with curl
Basic authentication can be used for every request.
```sh
API=https://example.org/api/v2
OBJECT=$API/objects/mir_mods_00000001

# list derivates, stores have the derivate type external_store or external_store_<type>
curl -u user:password -H 'Accept: application/json' "$OBJECT/derivates"

# create s3 store
curl -u user:password -i -H 'Content-Type: application/json' -d '{
  "type": "s3",
  "settings": {
    "protocol": "https",
    "endpoint": "s3.example.org",
    "bucket": "data",
    "accessKey": "...",
    "secretKey": "...",
    "pathStyleAccess": true
  },
  "downloadProxy": "internal",
  "title": "data"
}' "$OBJECT/external"

STORE=$OBJECT/derivates/mir_derivate_00000002/external

# return store
curl -u user:password "$STORE"

# list root directory
curl -u user:password "$STORE/contents/"

# list archive
curl -u user:password -H 'Accept: application/json' "$STORE/contents/data.zip"

# download file
curl -u user:password -LO "$STORE/contents/dir/file.txt"

# replace settings, including the secret key
curl -u user:password -X PUT -H 'Content-Type: application/json' -d '{
  "protocol": "https",
  "endpoint": "s3.example.org",
  "bucket": "data",
  "accessKey": "...",
  "secretKey": "...",
  "pathStyleAccess": true
}' "$STORE/settings"

# set download proxy
curl -u user:password -X PUT -H 'Content-Type: application/json' -d '{"id": "internal"}' "$STORE/download-proxy"

# delete store
curl -u user:password -X DELETE "$OBJECT/derivates/mir_derivate_00000002"
```
curl does not send credentials to the host of the presigned url when following the redirect.
With the download proxy `internal`, the redirect stays on the host of the application and curl sends the credentials
again, but the proxy servlet does not forward them.
Do not use `--location-trusted`, a presigned url is rejected if credentials are sent in addition.

### Download large files
Large files are best downloaded with curl, which resumes an interrupted download with `-C -`.
When downloading a file of 1 GB or more, the file browser recommends such a command.
Files that a guest can read are requested by their path, the command stays valid and can be repeated:
```
curl -L -C - -o file.zip "$STORE/contents/dir/file.zip"
```
For other files, the command contains the download url, which is only valid as configured by
`MCR.ExternalStore.DownloadUrl.Validity` and has to be copied again afterwards.
Scripts with credentials can always request the path, every request gets a new download url:
```
curl -L -u user -C - -o file.zip "$STORE/contents/dir/file.zip"
```

### Limitations
Paths are addressed by path segments.
Keys with empty segments (e.g. `a//b`) or with the segments `.` and `..` cannot be accessed,
because they are normalized by clients and servlet containers.

## How can I test local?
You can use MinIO as S3 compatible store with Docker.
See [examples/minio](examples/minio/README.md) for a ready-to-use setup and the settings to link a bucket.

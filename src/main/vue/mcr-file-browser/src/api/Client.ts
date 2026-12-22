/*
* This file is part of ***  M y C o R e  ***
* See http://www.mycore.de/ for details.
*
* MyCoRe is free software: you can redistribute it and/or modify
* it under the terms of the GNU General Public License as published by
* the Free Software Foundation, either version 3 of the License, or
* (at your option) any later version.
*
* MyCoRe is distributed in the hope that it will be useful,
* but WITHOUT ANY WARRANTY; without even the implied warranty of
* MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
* GNU General Public License for more details.
*
* You should have received a copy of the GNU General Public License
* along with MyCoRe.  If not, see <http://www.gnu.org/licenses/>.
*/

import {
  S3BucketSettings,
  Token,
  TokenResponse,
  toSettingsRequest,
} from '@/model';

const getObjectUrl = (baseUrl: string, objectId: string) => `${baseUrl}api/v2/objects/${objectId}`;

const getStoreUrl = (baseUrl: string, objectId: string, derivateId: string) => (
  `${getObjectUrl(baseUrl, objectId)}/derivates/${derivateId}/external`
);

const encodePath = (path: string) => path.split('/').map(encodeURIComponent).join('/');

const getAuthorizationHeaders = (token?: Token): HeadersInit => {
  if (!token) {
    return {};
  }

  return {
    Authorization: `${token.tokenType} ${token.accessToken}`,
  };
};

export const getErrorMessage = async (response: Response): Promise<string> => {
  try {
    const error = await response.json();
    return [error.message, error.detail].filter((m) => m).join(': ');
  } catch (e) {
    return response.statusText;
  }
};

export const deleteDerivate = (
  baseUrl: string,
  objectId: string,
  derivateId: string,
  token?: Token,
) => fetch(`${getObjectUrl(baseUrl, objectId)}/derivates/${derivateId}`, {
  method: 'DELETE',
  headers: getAuthorizationHeaders(token),
});

export const createS3Store = (
  baseUrl: string,
  objectId: string,
  bucketSettings: S3BucketSettings,
  downloadProxy: string | null,
  title: string,
  token?: Token,
) => fetch(`${getObjectUrl(baseUrl, objectId)}/external`, {
  method: 'POST',
  headers: {
    'Content-Type': 'application/json',
    ...getAuthorizationHeaders(token),
  },
  body: JSON.stringify({
    type: 's3',
    settings: toSettingsRequest(bucketSettings),
    downloadProxy,
    title,
  }),
});

export const updateStoreSettings = (
  baseUrl: string,
  objectId: string,
  derivateId: string,
  bucketSettings: S3BucketSettings,
  token?: Token,
) => fetch(`${getStoreUrl(baseUrl, objectId, derivateId)}/settings`, {
  method: 'PUT',
  headers: {
    'Content-Type': 'application/json',
    ...getAuthorizationHeaders(token),
  },
  body: JSON.stringify(toSettingsRequest(bucketSettings)),
});

export const updateDownloadProxy = (
  baseUrl: string,
  objectId: string,
  derivateId: string,
  downloadProxy: string | null,
  token?: Token,
) => fetch(`${getStoreUrl(baseUrl, objectId, derivateId)}/download-proxy`, {
  method: 'PUT',
  headers: {
    'Content-Type': 'application/json',
    ...getAuthorizationHeaders(token),
  },
  body: JSON.stringify({ id: downloadProxy }),
});

export const getStore = (
  baseUrl: string,
  objectId: string,
  derivateId: string,
  token?: Token,
) => fetch(getStoreUrl(baseUrl, objectId, derivateId), {
  headers: {
    Accept: 'application/json',
    ...getAuthorizationHeaders(token),
  },
});

export const resolveArchives = (
  baseUrl: string,
  objectId: string,
  derivateId: string,
  token?: Token,
) => fetch(`${getStoreUrl(baseUrl, objectId, derivateId)}/archives`, {
  method: 'POST',
  headers: getAuthorizationHeaders(token),
});

export const getStoreSettings = (
  baseUrl: string,
  objectId: string,
  derivateId: string,
  token?: Token,
) => fetch(`${getStoreUrl(baseUrl, objectId, derivateId)}/settings`, {
  headers: {
    Accept: 'application/json',
    ...getAuthorizationHeaders(token),
  },
});

export const getDownloadProxies = (
  baseUrl: string,
  token?: Token,
) => fetch(`${baseUrl}api/v2/external/download-proxies`, {
  headers: {
    Accept: 'application/json',
    ...getAuthorizationHeaders(token),
  },
});

export const getDownloadToken = (
  baseUrl: string,
  objectId: string,
  derivateId: string,
  path: string,
  token?: Token,
) => fetch(`${getStoreUrl(baseUrl, objectId, derivateId)}/download-url/${encodePath(path)}`, {
  headers: getAuthorizationHeaders(token),
});

export const getContentsUrl = (
  baseUrl: string,
  objectId: string,
  derivateId: string,
  path: string,
) => `${getStoreUrl(baseUrl, objectId, derivateId)}/contents/${encodePath(path)}`;

export type CommandShell = 'posix' | 'powershell';

const quoteShell = (value: string) => `'${value.replace(/'/g, "'\\''")}'`;

const quotePowerShell = (value: string) => `'${value.replace(/'/g, "''")}'`;

export const getCurlCommand = (
  url: string,
  fileName: string,
  followRedirect: boolean,
  shell: CommandShell = 'posix',
) => {
  const quote = shell === 'powershell' ? quotePowerShell : quoteShell;
  return [shell === 'powershell' ? 'curl.exe' : 'curl', followRedirect ? '-L' : null, '-C', '-', '-o',
    quote(fileName), quote(url)]
    .filter((part) => part !== null)
    .join(' ');
};

export const listDirectory = (
  baseUrl: string,
  objectId: string,
  derivateId: string,
  path?: string,
  token?: Token,
) => {
  const contentsUrl = `${getStoreUrl(baseUrl, objectId, derivateId)}/contents`;
  const url = path ? `${contentsUrl}/${encodePath(path)}` : contentsUrl;
  return fetch(url, {
    headers: {
      Accept: 'application/json',
      ...getAuthorizationHeaders(token),
    },
  });
};

const getJWT = (baseUrl: string) => fetch(`${baseUrl}rsc/jwt`, {
  credentials: 'include',
});

const fetchToken = async (baseUrl: string): Promise<Token | undefined> => {
  if (process.env.NODE_ENV !== 'production') {
    return {
      tokenType: 'Basic',
      accessToken: 'YWRtaW5pc3RyYXRvcjphbGxlc3dpcmRndXQ=',
    };
  }
  const resp = await getJWT(baseUrl);
  if (resp.ok) {
    const tokenResponse: TokenResponse = await resp.json();
    if (tokenResponse.login_success) {
      return {
        tokenType: tokenResponse.token_type,
        accessToken: tokenResponse.access_token,
      };
    }
  }
  console.error('Error while fetching JWT');
  return undefined;
};

let tokenPromise: Promise<Token | undefined> | undefined;

export const loadToken = (baseUrl: string): Promise<Token | undefined> => {
  if (tokenPromise === undefined) {
    tokenPromise = fetchToken(baseUrl);
  }
  return tokenPromise;
};

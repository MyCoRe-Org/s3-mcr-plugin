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

// eslint-disable-next-line no-shadow
export enum FileFlag {
  ARCHIVE = 'ARCHIVE',
  ARCHIVE_ENTRY = 'ARCHIVE_ENTRY',
}

// eslint-disable-next-line no-shadow
export enum FileCapability {
  DOWNLOAD = 'DOWNLOAD',
}

export type FileInfo = {
  name: string,
  parentPath: string,
  size?: number,
  lastModified?: string,
  checksum?: string,
  isDirectory: boolean,
  capabilities: FileCapability[],
  flags: FileFlag[],
};

// eslint-disable-next-line no-shadow
export enum IndexStatus {
  PENDING = 'PENDING',
  READY = 'READY',
  FAILED = 'FAILED',
}

export type StoreInfo = {
  type: string;
  indexStatus: IndexStatus;
  archiveIndexStatus: IndexStatus;
  resolveArchivesEnabled: boolean;
  downloadProxy: string | null;
};

export type StoreDerivate = {
  id: string;
  title: string;
  canEdit: boolean;
  canManage: boolean;
  canDelete: boolean;
  guestReadable?: boolean;
};

export type DownloadProxy = {
  id: string;
};

export type TokenResponse = {
  // eslint-disable-next-line camelcase
  token_type: 'Bearer';
  // eslint-disable-next-line camelcase
  access_token: string;
  // eslint-disable-next-line camelcase
  login_success: boolean;
};

export type Token = {
  tokenType: string;
  accessToken: string;
}

export type S3BucketSettings = {
  protocol: string;
  endpoint: string;
  bucket: string;
  accessKey: string;
  secretKey: string;
  signingRegion?: string;
  pathStyleAccess: boolean;
  directory?: string;
};

export const newS3BucketSettings = (settings?: Partial<S3BucketSettings>): S3BucketSettings => ({
  protocol: settings?.protocol ?? 'https',
  endpoint: settings?.endpoint ?? '',
  bucket: settings?.bucket ?? '',
  accessKey: settings?.accessKey ?? '',
  secretKey: '',
  signingRegion: settings?.signingRegion ?? '',
  pathStyleAccess: settings?.pathStyleAccess ?? true,
  directory: settings?.directory ?? '',
});

export const toSettingsRequest = (settings: S3BucketSettings): Record<string, unknown> => {
  const request: Record<string, unknown> = {
    protocol: settings.protocol,
    endpoint: settings.endpoint.trim(),
    bucket: settings.bucket.trim(),
    accessKey: settings.accessKey.trim(),
    secretKey: settings.secretKey,
    pathStyleAccess: settings.pathStyleAccess,
  };
  if (settings.signingRegion && settings.signingRegion.trim() !== '') {
    request.signingRegion = settings.signingRegion.trim();
  }
  if (settings.directory && settings.directory.trim() !== '') {
    request.directory = settings.directory.trim();
  }
  return request;
};

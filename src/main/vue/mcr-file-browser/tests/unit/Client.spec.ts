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
  createS3Store,
  getContentsUrl,
  getCurlCommand,
  getErrorMessage,
  listDirectory,
  resolveArchives,
  updateDownloadProxy,
  updateStoreSettings,
} from '@/api/Client';
import { newS3BucketSettings, Token } from '@/model';
import { fakeResponse } from './helpers';

const BASE_URL = 'https://example.org/mir/';
const TOKEN: Token = { tokenType: 'Bearer', accessToken: 'abc' };

const fetchMock = jest.fn();

beforeEach(() => {
  fetchMock.mockReset();
  fetchMock.mockResolvedValue(fakeResponse({}));
  window.fetch = fetchMock;
});

const lastRequest = (): [string, RequestInit] => (
  fetchMock.mock.calls[fetchMock.mock.calls.length - 1]
);

describe('Client', () => {
  it('creates a store with title and download proxy', async () => {
    const settings = {
      ...newS3BucketSettings(), endpoint: 's3', bucket: 'b', accessKey: 'a',
    };
    await createS3Store(BASE_URL, 'mir_mods_00000001', settings, 'internal', 'My bucket', TOKEN);
    const [url, init] = lastRequest();
    expect(url).toBe('https://example.org/mir/api/v2/objects/mir_mods_00000001/external');
    expect(init.method).toBe('POST');
    expect((init.headers as Record<string, string>).Authorization).toBe('Bearer abc');
    const body = JSON.parse(init.body as string);
    expect(body.type).toBe('s3');
    expect(body.title).toBe('My bucket');
    expect(body.downloadProxy).toBe('internal');
    expect(body.settings.bucket).toBe('b');
  });

  it('updates the settings with PUT', async () => {
    const settings = { ...newS3BucketSettings(), endpoint: 's3', secretKey: 's' };
    await updateStoreSettings(BASE_URL, 'mir_mods_00000001', 'mir_derivate_00000001', settings, TOKEN);
    const [url, init] = lastRequest();
    expect(url).toBe(
      'https://example.org/mir/api/v2/objects/mir_mods_00000001/derivates/mir_derivate_00000001/external/settings',
    );
    expect(init.method).toBe('PUT');
    expect(JSON.parse(init.body as string).secretKey).toBe('s');
  });

  it('updates and removes the download proxy', async () => {
    await updateDownloadProxy(BASE_URL, 'mir_mods_00000001', 'mir_derivate_00000001', 'internal', TOKEN);
    let [url, init] = lastRequest();
    expect(url).toMatch(/\/external\/download-proxy$/);
    expect(init.method).toBe('PUT');
    expect(JSON.parse(init.body as string)).toEqual({ id: 'internal' });
    await updateDownloadProxy(BASE_URL, 'mir_mods_00000001', 'mir_derivate_00000001', null, TOKEN);
    [url, init] = lastRequest();
    expect(JSON.parse(init.body as string)).toEqual({ id: null });
  });

  it('encodes path segments when listing a directory', async () => {
    await listDirectory(BASE_URL, 'mir_mods_00000001', 'mir_derivate_00000001', 'a b/c#d', TOKEN);
    const [url] = lastRequest();
    expect(url).toMatch(/\/external\/contents\/a%20b\/c%23d$/);
  });

  it('builds error messages from the response body', async () => {
    const response = fakeResponse({ message: 'Bad', detail: 'Access Denied' }, 400);
    expect(await getErrorMessage(response)).toBe('Bad: Access Denied');
    expect(await getErrorMessage(fakeResponse('no json', 500, 'Error'))).toBe('Error');
  });

  it('builds the contents url of a file', () => {
    expect(getContentsUrl(BASE_URL, 'mir_mods_00000001', 'mir_derivate_00000001', 'dir/a b.zip')).toBe(
      'https://example.org/mir/api/v2/objects/mir_mods_00000001/derivates/mir_derivate_00000001/external'
        + '/contents/dir/a%20b.zip',
    );
  });

  it('builds a resumable curl command with quoted arguments', () => {
    expect(getCurlCommand('https://example.org/esp/x?token=a&b', "it's.zip", false))
      .toBe("curl -C - -o 'it'\\''s.zip' 'https://example.org/esp/x?token=a&b'");
    expect(getCurlCommand('https://example.org/contents/a.zip', 'a.zip', true))
      .toBe("curl -L -C - -o 'a.zip' 'https://example.org/contents/a.zip'");
  });

  it('builds a curl command for PowerShell', () => {
    expect(getCurlCommand('https://example.org/esp/x?token=a&b', "it's.zip", false, 'powershell'))
      .toBe("curl.exe -C - -o 'it''s.zip' 'https://example.org/esp/x?token=a&b'");
  });

  it('resolves the archives of a store', async () => {
    await resolveArchives(BASE_URL, 'mir_mods_00000001', 'mir_derivate_00000001', TOKEN);
    const [url, init] = lastRequest();
    expect(url).toBe('https://example.org/mir/api/v2/objects/mir_mods_00000001/derivates/mir_derivate_00000001'
      + '/external/archives');
    expect(init.method).toBe('POST');
    expect((init.headers as Record<string, string>).Authorization).toBe('Bearer abc');
  });
});

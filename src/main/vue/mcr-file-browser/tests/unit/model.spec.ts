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

import { newS3BucketSettings, toSettingsRequest } from '@/model';

describe('newS3BucketSettings', () => {
  it('uses https and path style access by default', () => {
    const settings = newS3BucketSettings();
    expect(settings.protocol).toBe('https');
    expect(settings.pathStyleAccess).toBe(true);
    expect(settings.endpoint).toBe('');
  });

  it('never takes over the secret key', () => {
    const settings = newS3BucketSettings({ bucket: 'b', secretKey: 'secret' });
    expect(settings.bucket).toBe('b');
    expect(settings.secretKey).toBe('');
  });

  it('keeps disabled path style access', () => {
    expect(newS3BucketSettings({ pathStyleAccess: false }).pathStyleAccess).toBe(false);
  });
});

describe('toSettingsRequest', () => {
  it('trims values and omits empty optional settings', () => {
    const request = toSettingsRequest({
      protocol: 'https',
      endpoint: ' s3.example.org ',
      bucket: ' bucket ',
      accessKey: ' key ',
      secretKey: ' secret ',
      signingRegion: ' ',
      pathStyleAccess: false,
      directory: '',
    });
    expect(request).toEqual({
      protocol: 'https',
      endpoint: 's3.example.org',
      bucket: 'bucket',
      accessKey: 'key',
      secretKey: ' secret ',
      pathStyleAccess: false,
    });
  });

  it('includes region and directory when set', () => {
    const request = toSettingsRequest({
      ...newS3BucketSettings(),
      signingRegion: 'eu-central-1',
      directory: 'data/',
    });
    expect(request.signingRegion).toBe('eu-central-1');
    expect(request.directory).toBe('data/');
  });
});

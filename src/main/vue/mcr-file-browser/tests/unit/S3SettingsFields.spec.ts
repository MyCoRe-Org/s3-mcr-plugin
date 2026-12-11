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

import { mount } from '@vue/test-utils';
import S3SettingsFields from '@/components/S3SettingsFields.vue';
import { newS3BucketSettings, S3BucketSettings } from '@/model';

jest.mock('@/i18n', () => ({ loadToObject: jest.fn().mockResolvedValue(undefined) }));

type Fields = {
  validate(): boolean;
  getSettings(): S3BucketSettings;
};

const mountFields = (initial = newS3BucketSettings()) => mount(S3SettingsFields, {
  propsData: { idPrefix: 'test', initial },
});

describe('S3SettingsFields', () => {
  it('marks missing required fields only after validation', async () => {
    const wrapper = mountFields();
    expect(wrapper.findAll('.is-invalid')).toHaveLength(0);
    const vm = wrapper.vm as unknown as Fields;
    expect(vm.validate()).toBe(false);
    await wrapper.vm.$nextTick();
    expect(wrapper.find('#test-endpoint').classes()).toContain('is-invalid');
    expect(wrapper.find('#test-secretKey').classes()).toContain('is-invalid');
    expect(wrapper.find('#test-protocol').classes()).not.toContain('is-invalid');
  });

  it('accepts complete settings', async () => {
    const wrapper = mountFields();
    await wrapper.find('#test-endpoint').setValue('s3.example.org');
    await wrapper.find('#test-bucket').setValue('bucket');
    await wrapper.find('#test-accessKey').setValue('key');
    await wrapper.find('#test-secretKey').setValue('secret');
    const vm = wrapper.vm as unknown as Fields;
    expect(vm.validate()).toBe(true);
    expect(vm.getSettings()).toMatchObject({
      protocol: 'https',
      endpoint: 's3.example.org',
      bucket: 'bucket',
      accessKey: 'key',
      secretKey: 'secret',
      pathStyleAccess: true,
    });
  });

  it('moves a protocol in the endpoint to the protocol field', async () => {
    const wrapper = mountFields();
    await wrapper.find('#test-endpoint').setValue('HTTP://minio.local:9000/');
    await wrapper.find('#test-endpoint').trigger('blur');
    const vm = wrapper.vm as unknown as Fields;
    expect(vm.getSettings().protocol).toBe('http');
    expect(vm.getSettings().endpoint).toBe('minio.local:9000');
  });

  it('starts from the initial settings without secret key', () => {
    const wrapper = mountFields(newS3BucketSettings({ endpoint: 's3', bucket: 'b', secretKey: 'x' }));
    expect((wrapper.find('#test-endpoint').element as HTMLInputElement).value).toBe('s3');
    expect((wrapper.find('#test-secretKey').element as HTMLInputElement).value).toBe('');
  });

  it('opens the advanced settings when they are not the default', () => {
    expect(mountFields().find('details').attributes('open')).toBeUndefined();
    const custom = mountFields(newS3BucketSettings({ signingRegion: 'eu-central-1' }));
    expect(custom.find('details').attributes('open')).toBeDefined();
  });
});

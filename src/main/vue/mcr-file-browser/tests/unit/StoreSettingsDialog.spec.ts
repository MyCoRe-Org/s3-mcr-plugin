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
import StoreSettingsDialog from '@/components/StoreSettingsDialog.vue';
import { fakeResponse, flush, modalStub } from './helpers';

jest.mock('@/i18n', () => ({ loadToObject: jest.fn().mockResolvedValue(undefined) }));

type Dialog = {
  load(): Promise<void>;
  saveSettings(): Promise<void>;
  saveDownloadProxy(): Promise<void>;
  canEditSettings: boolean;
  editing: boolean;
  downloadProxy: string | null;
  settings: { pathStyleAccess: boolean, endpoint: string } | null;
};

const STORE_URL = 'https://example.org/api/v2/objects/mir_mods_00000001/derivates/mir_derivate_00000001/external';

const fetchMock = jest.fn();

const respond = (indexStatus = 'READY', archiveIndexStatus = 'READY') => (url: string, init?: RequestInit) => {
  if (init?.method === 'PUT') {
    return Promise.resolve(fakeResponse(null, 204));
  }
  if (url === STORE_URL) {
    return Promise.resolve(fakeResponse({
      type: 's3', indexStatus, archiveIndexStatus, downloadProxy: null,
    }));
  }
  if (url === `${STORE_URL}/settings`) {
    return Promise.resolve(fakeResponse({
      protocol: 'https', endpoint: 's3.example.org', bucket: 'bucket', accessKey: 'AKIAEXAMPLE3F2Q', pathStyleAccess: null,
    }));
  }
  return Promise.resolve(fakeResponse([{ id: 'internal' }]));
};

const mountDialog = async () => {
  const wrapper = mount(StoreSettingsDialog, {
    attachTo: document.body,
    propsData: {
      modalId: 'settings',
      baseUrl: 'https://example.org/',
      objectId: 'mir_mods_00000001',
      derivateId: 'mir_derivate_00000001',
    },
    stubs: { BModal: modalStub },
  });
  await (wrapper.vm as unknown as Dialog).load();
  await flush();
  return wrapper;
};

const putCalls = () => fetchMock.mock.calls.filter(([, init]) => init?.method === 'PUT');

beforeEach(() => {
  fetchMock.mockReset();
  fetchMock.mockImplementation(respond());
  window.fetch = fetchMock;
});

describe('StoreSettingsDialog', () => {
  it('shows the stored settings and treats missing path style access as disabled', async () => {
    const wrapper = await mountDialog();
    const vm = wrapper.vm as unknown as Dialog;
    expect(wrapper.text()).toContain('s3.example.org');
    expect(vm.settings?.pathStyleAccess).toBe(false);
    expect(vm.canEditSettings).toBe(true);
  });

  it('does not allow editing while the index is pending', async () => {
    fetchMock.mockImplementation(respond('PENDING'));
    const vm = (await mountDialog()).vm as unknown as Dialog;
    expect(vm.canEditSettings).toBe(false);
  });

  it('does not allow editing while the archives are pending', async () => {
    fetchMock.mockImplementation(respond('READY', 'PENDING'));
    const wrapper = await mountDialog();
    const vm = wrapper.vm as unknown as Dialog;
    expect(vm.canEditSettings).toBe(false);
    await wrapper.setProps({ archiveIndexStatus: 'READY' });
    expect(vm.canEditSettings).toBe(true);
    expect(wrapper.find('.mcr-store-archive-index-status').exists()).toBe(false);
  });

  it('prefills the form and requires the secret key again', async () => {
    const wrapper = await mountDialog();
    const vm = wrapper.vm as unknown as Dialog;
    vm.editing = true;
    await flush();
    expect((wrapper.find('#settings-endpoint').element as HTMLInputElement).value).toBe('s3.example.org');
    expect((wrapper.find('#settings-pathStyleAccess').element as HTMLInputElement).checked).toBe(false);
    await vm.saveSettings();
    expect(putCalls()).toHaveLength(0);
    await wrapper.find('#settings-secretKey').setValue('secret');
    await vm.saveSettings();
    expect(putCalls()).toHaveLength(1);
    const [url, init] = putCalls()[0];
    expect(url).toBe(`${STORE_URL}/settings`);
    expect(JSON.parse(init.body)).toMatchObject({ endpoint: 's3.example.org', secretKey: 'secret' });
    expect(vm.editing).toBe(false);
  });

  it('saves the download proxy', async () => {
    const wrapper = await mountDialog();
    const vm = wrapper.vm as unknown as Dialog;
    await wrapper.find('#settings-downloadProxy').setValue('internal');
    await vm.saveDownloadProxy();
    const [url, init] = putCalls()[0];
    expect(url).toBe(`${STORE_URL}/download-proxy`);
    expect(JSON.parse(init.body)).toEqual({ id: 'internal' });
  });

  it('shows an error if the store cannot be reached', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));
    const vm = (await mountDialog()).vm as unknown as Dialog & { errorMessage: string | null };
    expect(vm.errorMessage).toBe('TypeError: Failed to fetch');
  });

  it('allows replacing settings that cannot be read', async () => {
    fetchMock.mockImplementation((url: string, init?: RequestInit) => (url === `${STORE_URL}/settings`
      && !init?.method ? Promise.resolve(fakeResponse({ message: 'cannot be read' }, 500))
      : respond()(url, init)));
    const wrapper = await mountDialog();
    const vm = wrapper.vm as unknown as Dialog;
    expect(vm.settings).toBeNull();
    expect(vm.canEditSettings).toBe(true);
    vm.editing = true;
    await flush();
    expect((wrapper.find('#settings-endpoint').element as HTMLInputElement).value).toBe('');
    await wrapper.find('#settings-endpoint').setValue('s3.example.org');
    await wrapper.find('#settings-bucket').setValue('bucket');
    await wrapper.find('#settings-accessKey').setValue('key');
    await wrapper.find('#settings-secretKey').setValue('secret');
    await vm.saveSettings();
    expect(putCalls()).toHaveLength(1);
    expect(vm.settings?.endpoint).toBe('s3.example.org');
  });

  it('shows type, title and a masked access key', async () => {
    const wrapper = await mountDialog();
    expect(wrapper.text()).toContain('S3');
    expect(wrapper.text()).toContain('AKIA••••3F2Q');
    expect(wrapper.text()).not.toContain('AKIAEXAMPLE3F2Q');
  });

  it('shows the status of the file list next to the title', async () => {
    const wrapper = await mountDialog();
    expect(wrapper.find('.mcr-store-index-status').classes()).toContain('badge-success');
    expect(wrapper.find('.mcr-store-archive-index-status').exists()).toBe(false);
  });

  it.each([
    ['PENDING', 'badge-info'],
    ['FAILED', 'badge-warning'],
  ])('shows the archive status %s', async (archiveIndexStatus, badgeClass) => {
    fetchMock.mockImplementation(respond('READY', archiveIndexStatus));
    const wrapper = await mountDialog();
    expect(wrapper.find('.mcr-store-archive-index-status').classes()).toContain(badgeClass);
  });
});

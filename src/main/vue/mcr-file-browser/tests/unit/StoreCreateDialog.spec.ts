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

import { mount, Wrapper } from '@vue/test-utils';
import StoreCreateDialog from '@/components/StoreCreateDialog.vue';
import { fakeResponse, flush, modalStub } from './helpers';

jest.mock('@/i18n', () => ({ loadToObject: jest.fn().mockResolvedValue(undefined) }));

type Dialog = {
  reset(): Promise<void>;
  save(): Promise<void>;
  errorMessage: string | null;
  saving: boolean;
};

const fetchMock = jest.fn();

const mountDialog = async () => {
  const wrapper = mount(StoreCreateDialog, {
    propsData: { modalId: 'create', baseUrl: 'https://example.org/', objectId: 'mir_mods_00000001' },
    stubs: { BModal: modalStub },
  });
  await (wrapper.vm as unknown as Dialog).reset();
  await flush();
  return wrapper;
};

const fillRequired = async (wrapper: Wrapper<Vue>) => {
  await wrapper.find('#create-endpoint').setValue('s3.example.org');
  await wrapper.find('#create-bucket').setValue('bucket');
  await wrapper.find('#create-accessKey').setValue('key');
  await wrapper.find('#create-secretKey').setValue('secret');
};

const postCalls = () => fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST');

beforeEach(() => {
  fetchMock.mockReset();
  fetchMock.mockImplementation((url: string) => Promise.resolve(
    url.endsWith('download-proxies') ? fakeResponse([{ id: 'internal' }]) : fakeResponse({}, 201),
  ));
  window.fetch = fetchMock;
});

describe('StoreCreateDialog', () => {
  it('offers the configured download proxies', async () => {
    const wrapper = await mountDialog();
    const options = wrapper.findAll('#create-downloadProxy option');
    expect(options.wrappers.map((o) => o.text())).toContain('internal');
  });

  it('does not send incomplete settings', async () => {
    const wrapper = await mountDialog();
    await (wrapper.vm as unknown as Dialog).save();
    expect(postCalls()).toHaveLength(0);
    expect(wrapper.emitted('created')).toBeUndefined();
  });

  it('creates the store with the bucket as default title', async () => {
    const wrapper = await mountDialog();
    await fillRequired(wrapper);
    await (wrapper.vm as unknown as Dialog).save();
    const body = JSON.parse(postCalls()[0][1].body);
    expect(body.title).toBe('bucket');
    expect(body.downloadProxy).toBeNull();
    expect(wrapper.emitted('created')).toHaveLength(1);
  });

  it('sends the title and proxy that were entered', async () => {
    const wrapper = await mountDialog();
    await fillRequired(wrapper);
    await wrapper.find('#create-title').setValue('Research data');
    await wrapper.find('#create-downloadProxy').setValue('internal');
    await (wrapper.vm as unknown as Dialog).save();
    const body = JSON.parse(postCalls()[0][1].body);
    expect(body.title).toBe('Research data');
    expect(body.downloadProxy).toBe('internal');
  });

  it('sends only one request while saving', async () => {
    const wrapper = await mountDialog();
    await fillRequired(wrapper);
    const vm = wrapper.vm as unknown as Dialog;
    await Promise.all([vm.save(), vm.save()]);
    expect(postCalls()).toHaveLength(1);
  });

  it('shows the error of a failed connection test', async () => {
    fetchMock.mockImplementation((url: string) => Promise.resolve(url.endsWith('download-proxies')
      ? fakeResponse([]) : fakeResponse({ message: 'Invalid settings', detail: 'Access Denied' }, 400)));
    const wrapper = await mountDialog();
    await fillRequired(wrapper);
    await (wrapper.vm as unknown as Dialog).save();
    expect((wrapper.vm as unknown as Dialog).errorMessage).toBe('Invalid settings: Access Denied');
    expect((wrapper.vm as unknown as Dialog).saving).toBe(false);
    expect(wrapper.emitted('created')).toBeUndefined();
  });

  it('opens without download proxies if they cannot be loaded', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));
    const wrapper = await mountDialog();
    expect(wrapper.find('#create-downloadProxy').exists()).toBe(false);
  });

  it('offers the store types as tabs', async () => {
    const wrapper = await mountDialog();
    const tabs = wrapper.findAll('.nav-tabs .nav-link');
    expect(tabs.wrappers.map((t) => t.text())).toEqual(['S3']);
    expect(tabs.at(0).classes()).toContain('active');
  });
});

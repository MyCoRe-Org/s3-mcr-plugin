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
import FileBrowserDerivate from '@/components/FileBrowserDerivate.vue';
import { fakeResponse, flush } from './helpers';

jest.mock('@/i18n', () => ({ loadToObject: jest.fn().mockResolvedValue(undefined) }));

const fetchMock = jest.fn();

const mountBrowser = async () => {
  const wrapper = mount(FileBrowserDerivate, {
    propsData: {
      baseUrl: 'https://example.org/',
      objectId: 'mir_mods_00000001',
      derivateId: 'mir_derivate_00000001',
    },
  });
  await flush();
  await flush();
  return wrapper;
};

beforeEach(() => {
  fetchMock.mockReset();
  window.fetch = fetchMock;
});

describe('FileBrowserDerivate', () => {
  it('lists the files of the store', async () => {
    fetchMock.mockResolvedValue(fakeResponse([{
      name: 'a.txt',
      parentPath: '/',
      size: 1,
      isDirectory: false,
      capabilities: ['DOWNLOAD'],
      flags: [],
    }]));
    const wrapper = await mountBrowser();
    expect(wrapper.text()).toContain('a.txt');
    expect(wrapper.find('.alert-danger').exists()).toBe(false);
  });

  it('shows an error instead of an empty list if the store cannot be reached', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));
    const wrapper = await mountBrowser();
    expect(wrapper.find('.alert-danger').text()).toContain('Failed to fetch');
    expect(wrapper.find('table').exists()).toBe(false);
  });

  it('shows the error of a failed listing', async () => {
    fetchMock.mockResolvedValue(fakeResponse({ message: 'Store is not available' }, 502));
    const wrapper = await mountBrowser();
    expect(wrapper.find('.alert-danger').text()).toContain('Store is not available');
    expect(wrapper.find('table').exists()).toBe(false);
  });
});

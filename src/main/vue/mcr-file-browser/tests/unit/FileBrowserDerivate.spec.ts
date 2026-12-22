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
import FileBrowserDerivate from '@/components/FileBrowserDerivate.vue';
import { fakeResponse, flush, modalStub } from './helpers';

jest.mock('@/i18n', () => ({ loadToObject: jest.fn().mockResolvedValue(undefined) }));

const fetchMock = jest.fn();

const FILE = {
  name: 'a.zip',
  parentPath: '',
  size: 1,
  isDirectory: false,
  capabilities: ['DOWNLOAD'],
  flags: [],
};

const LARGE_FILE = { ...FILE, size: 2_000_000_000 };

const writeText = jest.fn();

const openMock = jest.fn();

const mountBrowser = async (guestReadable = false) => {
  const wrapper = mount(FileBrowserDerivate, {
    propsData: {
      baseUrl: 'https://example.org/',
      objectId: 'mir_mods_00000001',
      derivateId: 'mir_derivate_00000001',
      guestReadable,
    },
    stubs: { BModal: modalStub },
  });
  await flush();
  await flush();
  return wrapper;
};

beforeEach(() => {
  fetchMock.mockReset();
  window.fetch = fetchMock;
  openMock.mockReset();
  window.open = openMock;
  writeText.mockReset();
  writeText.mockResolvedValue(undefined);
  Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
});

const commandOf = (wrapper: Wrapper<Vue>) => (wrapper.find('[readonly]').element as HTMLInputElement).value;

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

  it('downloads small files directly', async () => {
    fetchMock.mockResolvedValueOnce(fakeResponse([FILE]))
      .mockResolvedValueOnce(fakeResponse({ url: 'https://s3.example.org/a.zip?sig=1' }));
    const wrapper = await mountBrowser();
    await wrapper.find('tbody a[aria-label]').trigger('click');
    await flush();
    expect(openMock).toHaveBeenCalledWith('https://s3.example.org/a.zip?sig=1');
    expect(wrapper.find('[readonly]').exists()).toBe(false);
  });

  it('recommends a command with the contents url for large guest readable files', async () => {
    fetchMock.mockResolvedValue(fakeResponse([LARGE_FILE]));
    const wrapper = await mountBrowser(true);
    await wrapper.find('tbody a[aria-label]').trigger('click');
    await flush();
    const command = "curl -L -C - -o 'a.zip' 'https://example.org/api/v2/objects/mir_mods_00000001/derivates/"
      + "mir_derivate_00000001/external/contents/a.zip'";
    expect(commandOf(wrapper)).toBe(command);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(openMock).not.toHaveBeenCalled();
    await wrapper.find('.mcr-fb-command-copy').trigger('click');
    await flush();
    expect(writeText).toHaveBeenCalledWith(command);
  });

  it('recommends a command with the download url for other large files', async () => {
    fetchMock.mockResolvedValueOnce(fakeResponse([LARGE_FILE]))
      .mockResolvedValueOnce(fakeResponse({ url: '/esp/mir_derivate_00000001/a.zip?token=t' }));
    const wrapper = await mountBrowser();
    await wrapper.find('tbody a[aria-label]').trigger('click');
    await flush();
    expect(fetchMock.mock.calls[1][0]).toMatch(/\/external\/download-url\/a\.zip$/);
    expect(commandOf(wrapper)).toBe(
      `curl -C - -o 'a.zip' '${window.location.origin}/esp/mir_derivate_00000001/a.zip?token=t'`,
    );
    expect(openMock).not.toHaveBeenCalled();
  });

  it('downloads large files in the browser on request', async () => {
    fetchMock.mockResolvedValueOnce(fakeResponse([LARGE_FILE]))
      .mockResolvedValueOnce(fakeResponse({ url: 'https://s3.example.org/a.zip?sig=1' }));
    const wrapper = await mountBrowser(true);
    await wrapper.find('tbody a[aria-label]').trigger('click');
    await flush();
    await wrapper.find('.btn-primary').trigger('click');
    await flush();
    expect(openMock).toHaveBeenCalledWith('https://s3.example.org/a.zip?sig=1');
  });

  it('switches the command to PowerShell', async () => {
    fetchMock.mockResolvedValue(fakeResponse([LARGE_FILE]));
    const wrapper = await mountBrowser(true);
    await wrapper.find('tbody a[aria-label]').trigger('click');
    await flush();
    const tabs = wrapper.findAll('.nav-tabs .nav-link');
    expect(tabs).toHaveLength(2);
    await tabs.at(1).trigger('click');
    expect(commandOf(wrapper)).toMatch(/^curl\.exe -L -C - -o 'a\.zip' 'https:\/\/example\.org\/api\//);
  });

  it('shows the command in one line on wide screens', async () => {
    fetchMock.mockResolvedValue(fakeResponse([LARGE_FILE]));
    const wrapper = await mountBrowser(true);
    await wrapper.find('tbody a[aria-label]').trigger('click');
    await flush();
    expect(wrapper.find('input[readonly]').exists()).toBe(true);
    expect(wrapper.find('.input-group-append .mcr-fb-command-copy').exists()).toBe(true);
    expect(wrapper.find('.nav-tabs').classes()).not.toContain('nav-fill');
  });

  it('wraps the command on small screens', async () => {
    const listeners: ((event: { matches: boolean }) => void)[] = [];
    window.matchMedia = jest.fn().mockReturnValue({
      matches: true,
      addEventListener: (type: string, listener: (event: { matches: boolean }) => void) => {
        listeners.push(listener);
      },
      removeEventListener: jest.fn(),
    });
    fetchMock.mockResolvedValue(fakeResponse([LARGE_FILE]));
    const wrapper = await mountBrowser(true);
    await wrapper.find('tbody a[aria-label]').trigger('click');
    await flush();
    expect(window.matchMedia).toHaveBeenCalledWith('(max-width: 575.98px)');
    expect(wrapper.find('textarea[readonly]').exists()).toBe(true);
    expect(wrapper.find('.nav-tabs').classes()).toContain('nav-fill');
    listeners.forEach((listener) => listener({ matches: false }));
    await flush();
    expect(wrapper.find('input[readonly]').exists()).toBe(true);
    wrapper.destroy();
    delete (window as { matchMedia?: unknown }).matchMedia;
  });
});

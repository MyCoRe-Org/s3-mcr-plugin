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
import App from '@/App.vue';
import { getErrorMessage, getStore, resolveArchives } from '@/api/Client';
import { fakeResponse, flush, modalStub } from './helpers';

jest.mock('@/i18n', () => ({
  loadToObject: jest.fn().mockImplementation((i18n: Record<string, string>) => {
    Object.keys(i18n).forEach((key) => {
      Object.assign(i18n, { [key]: key });
    });
    return Promise.resolve();
  }),
}));

jest.mock('@/api/Client', () => ({
  loadToken: jest.fn().mockResolvedValue(undefined),
  getStore: jest.fn(),
  deleteDerivate: jest.fn(),
  getErrorMessage: jest.fn(),
  resolveArchives: jest.fn(),
}));

const mountApp = async (canCreate: boolean) => {
  const wrapper = mount(App, {
    attachTo: document.getElementById('app-root') as HTMLElement,
    propsData: {
      baseUrl: 'https://example.org/',
      objectId: 'mir_mods_00000001',
      stores: '[]',
      canCreate,
    },
    stubs: {
      BModal: modalStub,
      StoreCreateDialog: true,
      StoreSettingsDialog: true,
    },
  });
  await flush();
  return wrapper;
};

beforeEach(() => {
  document.body.innerHTML = '<ul id="actions"><li class="mir-action-item mir-action-item-add-derivate"></li>'
    + '<li class="mir-action-item mir-action-item-copy-object"></li></ul><div id="app-root"></div>';
});

describe('App', () => {
  it('adds the create action to the actions menu of the object', async () => {
    const wrapper = await mountApp(true);
    const items = document.querySelectorAll('#actions > li');
    expect(items[1].className).toContain('mir-action-item-add-external-store');
    const show = jest.fn();
    wrapper.vm.$root.$on('bv::show::modal', show);
    (items[1].querySelector('a') as HTMLElement).click();
    expect(show).toHaveBeenCalledWith('mcr-fb-create');
    expect(wrapper.text()).not.toContain('noStores');
    wrapper.destroy();
    expect(document.querySelector('.mir-action-item-add-external-store')).toBeNull();
  });

  it('shows the create button if there is no actions menu', async () => {
    document.getElementById('actions')?.remove();
    const wrapper = await mountApp(true);
    expect(wrapper.text()).toContain('noStores');
    wrapper.destroy();
  });

  it('adds no create action without permission', async () => {
    const wrapper = await mountApp(false);
    expect(document.querySelector('.mir-action-item-add-external-store')).toBeNull();
    wrapper.destroy();
  });

  it('keeps the token reactive', async () => {
    const wrapper = await mountApp(false);
    expect(Object.keys(wrapper.vm.$data)).toContain('token');
    wrapper.destroy();
  });

  describe('index polling', () => {
    const getStoreMock = getStore as jest.Mock;

    const settle = async () => {
      for (let i = 0; i < 20; i += 1) {
        // eslint-disable-next-line no-await-in-loop
        await Promise.resolve();
      }
    };

    const status = (indexStatus: string, archiveIndexStatus = 'READY', resolveArchivesEnabled = true) => fakeResponse({
      type: 's3', indexStatus, archiveIndexStatus, resolveArchivesEnabled, downloadProxy: null,
    });

    type Hints = { resolveArchivesHint(id: string): string };

    const hintOf = (wrapper: ReturnType<typeof mount>) => (wrapper.vm as unknown as Hints)
      .resolveArchivesHint('mir_derivate_00000001');

    const mountPolling = async (canManage = false) => {
      const wrapper = mount(App, {
        attachTo: document.getElementById('app-root') as HTMLElement,
        propsData: {
          baseUrl: 'https://example.org/',
          objectId: 'mir_mods_00000001',
          stores: '[{"id":"mir_derivate_00000001","title":"Store","canEdit":false,'
            + `"canManage":${canManage},"canDelete":false}]`,
          canCreate: false,
        },
        stubs: { BModal: modalStub, FileBrowserDerivate: true },
      });
      await settle();
      return wrapper;
    };

    type AppState = {
      indexStatuses: Record<string, string>;
      archiveStatuses: Record<string, string>;
      reloadKeys: Record<string, number>;
    };

    const stateOf = (wrapper: ReturnType<typeof mount>) => wrapper.vm as unknown as AppState;

    const statusOf = (wrapper: ReturnType<typeof mount>) => stateOf(wrapper)
      .indexStatuses.mir_derivate_00000001;

    const archiveStatusOf = (wrapper: ReturnType<typeof mount>) => stateOf(wrapper)
      .archiveStatuses.mir_derivate_00000001;

    const resolveItem = (wrapper: ReturnType<typeof mount>) => wrapper.findAll('.dropdown-item')
      .filter((item) => item.text() === 'resolveArchives').at(0);

    const confirmResolve = (wrapper: ReturnType<typeof mount>) => wrapper.findAll('button')
      .filter((button) => button.text() === 'resolveArchives').at(0);

    const resolveArchivesConfirmed = async (wrapper: ReturnType<typeof mount>) => {
      await resolveItem(wrapper).find('a').trigger('click');
      await settle();
      await confirmResolve(wrapper).trigger('click');
    };

    beforeEach(() => {
      jest.useFakeTimers();
      getStoreMock.mockReset();
    });

    afterEach(() => {
      jest.useRealTimers();
    });

    it('keeps polling after a failed request', async () => {
      getStoreMock.mockResolvedValueOnce(status('PENDING'))
        .mockRejectedValueOnce(new TypeError('Failed to fetch'))
        .mockResolvedValueOnce(status('READY'));
      const wrapper = await mountPolling();
      jest.advanceTimersByTime(5000);
      await settle();
      expect(statusOf(wrapper)).toBe('PENDING');
      jest.advanceTimersByTime(10000);
      await settle();
      expect(statusOf(wrapper)).toBe('READY');
      wrapper.destroy();
    });

    it('stops polling a store that no longer exists', async () => {
      getStoreMock.mockResolvedValueOnce(status('PENDING'))
        .mockResolvedValueOnce(fakeResponse({}, 404));
      const wrapper = await mountPolling();
      jest.advanceTimersByTime(5000);
      await settle();
      jest.advanceTimersByTime(60000);
      await settle();
      expect(getStoreMock).toHaveBeenCalledTimes(2);
      wrapper.destroy();
    });

    it('polls the archives and reloads the files when they are ready', async () => {
      getStoreMock.mockResolvedValueOnce(status('READY', 'PENDING'))
        .mockResolvedValueOnce(status('READY', 'READY'));
      const wrapper = await mountPolling();
      expect(wrapper.text()).toContain('archivesPending');
      jest.advanceTimersByTime(5000);
      await settle();
      expect(archiveStatusOf(wrapper)).toBe('READY');
      expect(stateOf(wrapper).reloadKeys.mir_derivate_00000001).toBe(1);
      expect(wrapper.text()).not.toContain('archivesPending');
      wrapper.destroy();
    });

    it('resolves the archives again and polls them', async () => {
      getStoreMock.mockResolvedValueOnce(status('READY'))
        .mockResolvedValueOnce(status('READY', 'READY'));
      (resolveArchives as jest.Mock).mockResolvedValueOnce(fakeResponse({}, 202));
      const wrapper = await mountPolling(true);
      await resolveArchivesConfirmed(wrapper);
      await settle();
      expect(resolveArchives).toHaveBeenCalledWith(
        'https://example.org/',
        'mir_mods_00000001',
        'mir_derivate_00000001',
        undefined,
      );
      expect(archiveStatusOf(wrapper)).toBe('PENDING');
      jest.advanceTimersByTime(5000);
      await settle();
      expect(getStoreMock).toHaveBeenCalledTimes(2);
      expect(archiveStatusOf(wrapper)).toBe('READY');
      wrapper.destroy();
    });

    it('shows why the archives cannot be resolved again', async () => {
      getStoreMock.mockResolvedValueOnce(status('READY'));
      (resolveArchives as jest.Mock).mockResolvedValueOnce(fakeResponse({}, 409));
      (getErrorMessage as jest.Mock).mockResolvedValueOnce('Archives are pending');
      const wrapper = await mountPolling(true);
      await resolveArchivesConfirmed(wrapper);
      await settle();
      expect(wrapper.text()).toContain('resolveArchivesError Archives are pending');
      expect(archiveStatusOf(wrapper)).toBe('READY');
      wrapper.destroy();
    });

    it('sends one request when resolving the archives is clicked twice', async () => {
      getStoreMock.mockResolvedValue(status('READY'));
      let respond: (response: Response) => void = () => undefined;
      (resolveArchives as jest.Mock).mockReset().mockReturnValueOnce(new Promise((resolve) => {
        respond = resolve;
      }));
      const wrapper = await mountPolling(true);
      await resolveArchivesConfirmed(wrapper);
      expect(resolveItem(wrapper).find('a').classes()).toContain('disabled');
      await confirmResolve(wrapper).trigger('click');
      respond(fakeResponse({}, 202));
      await settle();
      expect(resolveArchives).toHaveBeenCalledTimes(1);
      wrapper.destroy();
    });

    it('resolves the archives only after confirmation', async () => {
      getStoreMock.mockResolvedValue(status('READY'));
      (resolveArchives as jest.Mock).mockReset();
      const wrapper = await mountPolling(true);
      await resolveItem(wrapper).find('a').trigger('click');
      await settle();
      expect(wrapper.text()).toContain('resolveArchivesModal');
      expect(resolveArchives).not.toHaveBeenCalled();
      wrapper.destroy();
    });

    it('disables resolving the archives while they are pending', async () => {
      getStoreMock.mockResolvedValue(status('READY', 'PENDING'));
      const wrapper = await mountPolling(true);
      expect(resolveItem(wrapper).find('a').classes()).toContain('disabled');
      expect(hintOf(wrapper)).toBe('resolveArchivesPending');
      wrapper.destroy();
    });

    it('disables resolving the archives if it is disabled', async () => {
      getStoreMock.mockResolvedValue(status('READY', 'READY', false));
      const wrapper = await mountPolling(true);
      expect(resolveItem(wrapper).find('a').classes()).toContain('disabled');
      expect(hintOf(wrapper)).toBe('resolveArchivesDisabled');
      wrapper.destroy();
    });

    it('allows resolving the archives without a hint if they are ready', async () => {
      getStoreMock.mockResolvedValue(status('READY'));
      const wrapper = await mountPolling(true);
      expect(resolveItem(wrapper).find('a').classes()).not.toContain('disabled');
      expect(hintOf(wrapper)).toBe('');
      wrapper.destroy();
    });

    it('stops polling when destroyed', async () => {
      getStoreMock.mockResolvedValue(status('PENDING'));
      const wrapper = await mountPolling();
      wrapper.destroy();
      jest.advanceTimersByTime(60000);
      await settle();
      expect(getStoreMock).toHaveBeenCalledTimes(1);
    });
  });
});

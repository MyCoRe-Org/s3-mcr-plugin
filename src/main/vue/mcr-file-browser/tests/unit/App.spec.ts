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
import { flush, modalStub } from './helpers';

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
});

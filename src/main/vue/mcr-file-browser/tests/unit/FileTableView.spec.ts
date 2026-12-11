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
import FileTableView from '@/components/FileTableView.vue';
import { FileCapability, FileFlag, FileInfo } from '@/model';
import { flush } from './helpers';

jest.mock('@/i18n', () => ({ loadToObject: jest.fn().mockResolvedValue(undefined) }));

type Table = {
  formatSize(bytes: number): string;
};

const file = (name: string, overrides: Partial<FileInfo> = {}): FileInfo => ({
  name,
  parentPath: '/',
  size: 1500,
  lastModified: '2026-09-11T09:19:32Z',
  isDirectory: false,
  capabilities: [FileCapability.DOWNLOAD],
  flags: [],
  ...overrides,
});

const mountTable = (fs: FileInfo[], isRoot = true) => mount(FileTableView, {
  propsData: { fs, isRoot, idPrefix: 'test' },
});

describe('FileTableView', () => {
  it('emits a download only from the download button', async () => {
    const wrapper = mountTable([file('a.txt')]);
    expect(wrapper.find('tbody td:first-child a').exists()).toBe(false);
    await wrapper.find('tbody a[aria-label]').trigger('click');
    expect(wrapper.emitted('fileDownloadClicked')?.[0][0].name).toBe('a.txt');
  });

  it('opens directories and archives instead of downloading them', async () => {
    const wrapper = mountTable([
      file('dir', { isDirectory: true, capabilities: [], size: undefined }),
      file('b.zip', { flags: [FileFlag.ARCHIVE] }),
    ]);
    const links = wrapper.findAll('tbody tr td:first-child a');
    await links.at(0).trigger('click');
    await links.at(1).trigger('click');
    expect(wrapper.emitted('fileClicked')?.map((e) => e[0].name).sort()).toEqual(['b.zip', 'dir']);
    expect(wrapper.emitted('fileDownloadClicked')).toBeUndefined();
  });

  it('shows no download link without the download capability', () => {
    const wrapper = mountTable([file('c.txt', { capabilities: [] })]);
    expect(wrapper.find('tbody a').exists()).toBe(false);
    expect(wrapper.text()).toContain('c.txt');
  });

  it('shows the size of empty files', () => {
    const wrapper = mountTable([file('empty.txt', { size: 0 })]);
    expect(wrapper.text()).toContain('0 bytes');
  });

  it('formats sizes with decimal units', () => {
    const vm = mountTable([]).vm as unknown as Table;
    expect(vm.formatSize(999)).toBe('999 bytes');
    expect(vm.formatSize(1500)).toMatch(/^1[.,]5 kB$/);
    expect(vm.formatSize(10_600_000_000)).toMatch(/^10[.,]6 GB$/);
  });

  it('offers the parent directory outside the root', async () => {
    const wrapper = mountTable([file('a.txt')], false);
    await wrapper.find('tbody tr a').trigger('click');
    expect(wrapper.emitted('backButtonClicked')).toHaveLength(1);
  });

  it('paginates and filters long lists', async () => {
    const files = Array.from({ length: 25 }, (_, i) => file(`file-${i}.txt`));
    const wrapper = mountTable(files);
    await wrapper.vm.$nextTick();
    expect(wrapper.findAll('tbody tr')).toHaveLength(20);
    expect(wrapper.find('.pagination').exists()).toBe(true);
    await wrapper.find('#test-filter').setValue('file-24');
    await flush();
    await wrapper.vm.$nextTick();
    expect(wrapper.findAll('tbody tr')).toHaveLength(1);
  });
});

<!--
  - This file is part of ***  M y C o R e  ***
  - See http://www.mycore.de/ for details.
  -
  - MyCoRe is free software: you can redistribute it and/or modify
  - it under the terms of the GNU General Public License as published by
  - the Free Software Foundation, either version 3 of the License, or
  - (at your option) any later version.
  -
  - MyCoRe is distributed in the hope that it will be useful,
  - but WITHOUT ANY WARRANTY; without even the implied warranty of
  - MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
  - GNU General Public License for more details.
  -
  - You should have received a copy of the GNU General Public License
  - along with MyCoRe.  If not, see <http://www.gnu.org/licenses/>.
-->

<template>
  <div class="mcr-file-table-view">
    <div
      v-if="fs.length > filterThreshold"
      class="mcr-file-table-toolbar d-flex align-items-center justify-content-between px-2 py-2">
      <small class="text-muted">{{ totalRows }} {{ i18n.entries }}</small>
      <div class="input-group input-group-sm mcr-file-table-filter">
        <div class="input-group-prepend">
          <span class="input-group-text"><i class="fas fa-search" aria-hidden="true" /></span>
        </div>
        <label class="sr-only" :for="`${idPrefix}-filter`">{{ i18n.filter }}</label>
        <input
          :id="`${idPrefix}-filter`"
          v-model="filter"
          class="form-control"
          type="search"
          :placeholder="i18n.filter">
      </div>
    </div>
    <b-table
      :id="`${idPrefix}-table`"
      :current-page="currentPage"
      :fields="fields"
      :items="fs"
      :per-page="perPage"
      :filter="filter"
      :filter-included-fields="['name']"
      :sort-compare-options="{ numeric: true }"
      :empty-text="i18n.empty"
      :empty-filtered-text="i18n.emptyFiltered"
      show-empty
      hover
      striped
      small
      class="mb-0"
      v-on:filtered="onFiltered">
      <template #top-row="" v-if="!isRoot">
        <td colspan="4">
          <a href="#" v-on:click.prevent="backButtonClicked">
            <i class="fas fa-level-up-alt mr-2" aria-hidden="true" />{{ i18n.parentDirectory }}
          </a>
        </td>
      </template>
      <template #cell(name)="data">
        <i class="fa-fw mr-1 text-muted" :class="getIcon(data.item)" aria-hidden="true" />
        <a
          v-if="isNavigable(data.item)"
          href="#"
          v-on:click.prevent="fileClicked(data.item)">{{ data.item.name }}</a>
        <span v-else>{{ data.item.name }}</span>
      </template>
      <template #cell(lastModified)="data">
        <span v-if="data.item.lastModified">{{ formatDate(data.item.lastModified) }}</span>
      </template>
      <template #cell(size)="data">
        <span v-if="!data.item.isDirectory && data.item.size != null">
          {{ formatSize(data.item.size) }}
        </span>
      </template>
      <template #cell(download)="data">
        <a
          v-if="isDownloadable(data.item)"
          href="#"
          :title="i18n.download"
          :aria-label="`${i18n.download}: ${data.item.name}`"
          v-on:click.prevent="fileDownloadClicked(data.item)">
          <i class="fas fa-download" aria-hidden="true" />
        </a>

      </template>
    </b-table>
    <b-pagination
      v-if="totalRows > perPage"
      v-model="currentPage"
      :per-page="perPage"
      :total-rows="totalRows"
      :aria-controls="`${idPrefix}-table`"
      size="sm"
      align="center"
      class="mt-2 mb-0" />
  </div>
</template>

<script lang="ts">
import {
  Component,
  Prop,
  Vue,
  Watch,
} from 'vue-property-decorator';
import I18n from '@/i18n';
import { BPagination, BTable } from 'bootstrap-vue';
import { FileCapability, FileFlag, FileInfo } from '@/model';

const SIZE_UNITS = ['bytes', 'kB', 'MB', 'GB', 'TB', 'PB'];

const ARCHIVE_EXTENSIONS = ['7z', 'bz2', 'gz', 'rar', 'tar', 'tgz', 'xz', 'zip'];

@Component({
  components: {
    BPagination,
    BTable,
  },
})
export default class FileTableView extends Vue {
  @Prop({ required: true })
  fs!: FileInfo[];

  @Prop({ required: true })
  isRoot!: boolean;

  @Prop({ required: true })
  idPrefix!: string;

  perPage = 20;

  filterThreshold = 10;

  currentPage = 1;

  filter = '';

  filteredRows: number | null = null;

  i18n: Record<string, string> = {
    fileSize: '',
    fileDate: '',
    fileName: '',
    download: '',
    filter: '',
    empty: '',
    emptyFiltered: '',
    entries: '',
    parentDirectory: '',
  };

  async created(): Promise<void> {
    await I18n.loadToObject(this.i18n);
  }

  get fields(): Record<string, unknown>[] {
    return [
      { key: 'name', label: this.i18n.fileName, sortable: true },
      {
        key: 'lastModified', label: this.i18n.fileDate, sortable: true, class: 'text-nowrap d-none d-sm-table-cell',
      },
      {
        key: 'size', label: this.i18n.fileSize, sortable: true, class: 'text-nowrap text-right',
      },
      { key: 'download', label: '', class: 'text-right text-nowrap' },
    ];
  }

  get totalRows(): number {
    return this.filteredRows ?? this.fs.length;
  }

  @Watch('fs')
  onFilesChange(): void {
    this.currentPage = 1;
    this.filter = '';
    this.filteredRows = null;
  }

  onFiltered(items: FileInfo[]): void {
    this.filteredRows = items.length;
    this.currentPage = 1;
  }

  isNavigable(file: FileInfo): boolean {
    return file.isDirectory || file.flags.includes(FileFlag.ARCHIVE);
  }

  isDownloadable(file: FileInfo): boolean {
    return !file.isDirectory && file.capabilities.includes(FileCapability.DOWNLOAD);
  }

  getIcon(file: FileInfo): string {
    if (file.isDirectory) {
      return 'fas fa-folder';
    }
    const extension = file.name.includes('.') ? file.name.split('.').pop()?.toLowerCase() : undefined;
    if (file.flags.includes(FileFlag.ARCHIVE) || ARCHIVE_EXTENSIONS.includes(extension ?? '')) {
      return 'fas fa-file-archive';
    }
    return 'fas fa-file';
  }

  fileClicked(file: FileInfo): void {
    this.$emit('fileClicked', file);
  }

  fileDownloadClicked(file: FileInfo): void {
    this.$emit('fileDownloadClicked', file);
  }

  backButtonClicked(): void {
    this.$emit('backButtonClicked');
  }

  formatDate(date: string): string {
    return new Date(date).toLocaleString(document.documentElement.lang || undefined, {
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
    });
  }

  formatSize(bytes: number): string {
    let size = bytes;
    let unit = 0;
    while (size >= 1000 && unit < SIZE_UNITS.length - 1) {
      size /= 1000;
      unit += 1;
    }
    const digits = unit === 0 ? 0 : 1;
    return `${size.toLocaleString(document.documentElement.lang || undefined, {
      minimumFractionDigits: digits,
      maximumFractionDigits: digits,
    })} ${SIZE_UNITS[unit]}`;
  }
}
</script>

<style scoped>
.mcr-file-table-toolbar {
  border-bottom: 1px solid #dee2e6;
}

.mcr-file-table-filter {
  max-width: 16rem;
}
</style>

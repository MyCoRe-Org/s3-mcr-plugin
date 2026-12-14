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
  <div>
    <BreadcrumbView
      v-if="crumbs.length > 1"
      :crumbs="crumbs"
      v-on:crumbClicked="crumbClickedBreadCrumbView"/>
    <b-alert :show="errorMessage !== null" variant="danger" class="m-2" dismissible
      v-on:dismissed="errorMessage = null">
      {{ errorMessage }}
    </b-alert>
    <div v-if="loading" class="text-center my-3">
      <b-spinner :label="i18n.loading"></b-spinner>
    </div>
    <FileTableView
      v-else-if="!listFailed"
      :fs="files"
      :isRoot="crumbs.length <= 1"
      :id-prefix="`mcr-fb-${derivateId}`"
      v-on:backButtonClicked="backButtonClickedFileTableView"
      v-on:fileClicked="fileClickedFileTableView"
      v-on:fileDownloadClicked="fileDownloadClickedFileTableView"
    />
    <b-modal
      :id="`mcr-fb-${derivateId}-large-download`"
      v-model="largeDownloadShown"
      :title="i18n.largeDownloadTitle"
      size="lg"
      v-on:hidden="largeDownload = null">
      <p>{{ i18n.largeDownloadText }}</p>
      <div v-if="commandLoading" class="text-center my-2">
        <b-spinner small :label="i18n.loading"></b-spinner>
      </div>
      <template v-else-if="command !== null">
        <ul
          class="nav nav-tabs mb-2"
          :class="{ 'nav-fill flex-nowrap': compact }"
          role="tablist">
          <li v-for="shell in commandShells" :key="shell.id" class="nav-item">
            <a
              href="#"
              class="nav-link"
              :class="{ active: shell.id === commandShell }"
              role="tab"
              :aria-selected="shell.id === commandShell ? 'true' : 'false'"
              v-on:click.prevent="selectCommandShell(shell.id)">
              <i class="mr-1" :class="shell.icon" aria-hidden="true" />{{ i18n[shell.label] }}
            </a>
          </li>
        </ul>
        <template v-if="compact">
          <div class="d-flex align-items-end justify-content-between mb-2">
            <label class="mb-0" :for="`mcr-fb-${derivateId}-command`">{{ i18n.command }}</label>
            <button
              class="btn btn-outline-secondary btn-sm mcr-fb-command-copy"
              type="button"
              v-on:click="copyCommand">
              <i class="fas" :class="commandCopied ? 'fa-check' : 'fa-copy'" aria-hidden="true" />
              {{ commandCopied ? i18n.commandCopied : i18n.commandCopy }}
            </button>
          </div>
          <textarea
            :id="`mcr-fb-${derivateId}-command`"
            class="form-control text-monospace mcr-fb-command"
            rows="3"
            readonly
            :value="command"
            v-on:focus="$event.target.select()" />
        </template>
        <template v-else>
          <label :for="`mcr-fb-${derivateId}-command`">{{ i18n.command }}</label>
          <div class="input-group">
            <input
              :id="`mcr-fb-${derivateId}-command`"
              class="form-control text-monospace"
              type="text"
              readonly
              :value="command"
              v-on:focus="$event.target.select()">
            <div class="input-group-append">
              <button
                class="btn btn-outline-secondary mcr-fb-command-copy"
                type="button"
                v-on:click="copyCommand">
                <i class="fas" :class="commandCopied ? 'fa-check' : 'fa-copy'" aria-hidden="true" />
                {{ commandCopied ? i18n.commandCopied : i18n.commandCopy }}
              </button>
            </div>
          </div>
        </template>
        <small v-if="commandShell === 'powershell'" class="form-text text-muted">
          {{ i18n.commandPowerShellHint }}
        </small>
        <small v-if="!guestReadable" class="form-text text-muted">{{ i18n.commandExpires }}</small>
      </template>
      <b-alert :show="commandError !== null" variant="danger" class="mt-2 mb-0">
        {{ commandError }}
      </b-alert>
      <template #modal-footer>
        <button type="button" class="btn btn-secondary" v-on:click="largeDownloadShown = false">
          {{ i18n.cancel }}
        </button>
        <button type="button" class="btn btn-primary" v-on:click="downloadAnyway">
          {{ i18n.downloadAnyway }}
        </button>
      </template>
    </b-modal>
  </div>
</template>

<script lang="ts">
import {
  Component,
  Prop,
  Vue,
  Watch,
} from 'vue-property-decorator';
import FileTableView from '@/components/FileTableView.vue';
import BreadcrumbView, { Crumb } from '@/components/BreadcrumbView.vue';
import {
  FileInfo,
  FileCapability,
  FileFlag,
  Token,
} from '@/model';
import { BAlert, BModal, BSpinner } from 'bootstrap-vue';
import I18n from '@/i18n';
import {
  CommandShell,
  getContentsUrl,
  getCurlCommand,
  getDownloadToken,
  getErrorMessage,
  listDirectory,
} from '@/api/Client';

const LARGE_FILE_SIZE = 1e9;

type CommandTarget = {
  url: string;
  fileName: string;
  followRedirect: boolean;
};

const COMMAND_SHELLS: { id: CommandShell, label: string, icon: string }[] = [
  { id: 'posix', label: 'commandShellPosix', icon: 'fas fa-terminal' },
  { id: 'powershell', label: 'commandShellPowerShell', icon: 'fas fa-desktop' },
];

const isWindows = () => /windows/i.test(navigator.userAgent);

const COMPACT_QUERY = '(max-width: 575.98px)';

const copyToClipboard = async (text: string): Promise<boolean> => {
  if (!navigator.clipboard) {
    return false;
  }
  try {
    await navigator.clipboard.writeText(text);
    return true;
  } catch (e) {
    return false;
  }
};

@Component({
  components: {
    BreadcrumbView,
    FileTableView,
    BAlert,
    BModal,
    BSpinner,
  },
})
export default class FileBrowserDerivate extends Vue {
  @Prop({
    required: true,
  })
  objectId!: string;

  @Prop({
    required: true,
  })
  baseUrl!: string;

  @Prop({
    required: true,
  })
  derivateId!: string;

  @Prop({
    required: false,
  })
  token?: Token;

  @Prop({ type: Boolean, default: false })
  guestReadable!: boolean;

  directoryPath = '';

  files: FileInfo[] = [];

  crumbs: Crumb[] = [];

  loading = false;

  errorMessage: string | null = null;

  listFailed = false;

  largeDownload: FileInfo | null = null;

  largeDownloadShown = false;

  commandTarget: CommandTarget | null = null;

  commandShells = COMMAND_SHELLS;

  commandShell: CommandShell = isWindows() ? 'powershell' : 'posix';

  commandLoading = false;

  commandCopied = false;

  commandError: string | null = null;

  compact = false;

  compactQuery: MediaQueryList | null = null;

  i18n: Record<string, string> = {
    loading: '',
    root: '',
    listError: '',
    command: '',
    commandCopy: '',
    commandCopied: '',
    commandShellPosix: '',
    commandShellPowerShell: '',
    commandPowerShellHint: '',
    commandExpires: '',
    largeDownloadTitle: '',
    largeDownloadText: '',
    downloadAnyway: '',
    cancel: '',
    downloadError: '',
  };

  breadcrumbChange(path: string): void {
    this.crumbs = [];
    const until = [];
    const crumbLabels = path.split('/');
    for (let i = 0; i < crumbLabels.length; i += 1) {
      if (crumbLabels[i] !== '') {
        until.push(crumbLabels[i]);
        this.crumbs.push({
          id: `${until.join('/')}`,
          label: until.length === 1 ? this.i18n.root : crumbLabels[i],
        });
      }
    }
  }

  async onDirectoryChange(): Promise<void> {
    this.loading = true;
    this.errorMessage = null;
    this.listFailed = false;
    this.files = [];
    try {
      if (this.directoryPath !== '') {
        this.breadcrumbChange(`${this.derivateId}/${this.directoryPath}`);
      } else {
        this.breadcrumbChange(this.derivateId);
      }
      const resp = await listDirectory(
        this.baseUrl,
        this.objectId,
        this.derivateId,
        this.directoryPath,
        this.token,
      );
      if (!resp.ok) {
        this.listFailed = true;
        this.errorMessage = `${this.i18n.listError} ${await getErrorMessage(resp)}`;
        return;
      }
      this.files = await resp.json();
    } catch (e) {
      this.listFailed = true;
      this.errorMessage = `${this.i18n.listError} ${e}`;
    } finally {
      this.loading = false;
    }
  }

  async created(): Promise<void> {
    this.compactQuery = window.matchMedia?.(COMPACT_QUERY) ?? null;
    this.compactQuery?.addEventListener('change', this.onCompactChange);
    this.compact = this.compactQuery?.matches ?? false;
    await I18n.loadToObject(this.i18n);
    this.onDirectoryChange();
  }

  beforeDestroy(): void {
    this.compactQuery?.removeEventListener('change', this.onCompactChange);
  }

  onCompactChange(event: MediaQueryListEvent): void {
    this.compact = event.matches;
  }

  @Watch('objectId')
  @Watch('baseUrl')
  onPropChange(): void {
    this.onDirectoryChange();
  }

  @Watch('derivateId')
  onDerivateChange(): void {
    this.files = [];
    this.directoryPath = '';
    this.onDirectoryChange();
  }

  crumbClickedBreadCrumbView(crumb: Crumb): void {
    this.directoryPath = crumb.id.substring((`${this.derivateId}/`).length);
    this.onDirectoryChange();
  }

  backButtonClickedFileTableView(): void {
    if (this.directoryPath != null) {
      const parts = this.directoryPath.split('/');
      parts.pop();
      this.directoryPath = parts.length > 0 ? parts.join('/') : '';
      this.onDirectoryChange();
    }
  }

  async fileDownloadClickedFileTableView(file: FileInfo): Promise<void> {
    if (file.capabilities.indexOf(FileCapability.DOWNLOAD) === -1) {
      return;
    }
    if ((file.size ?? 0) >= LARGE_FILE_SIZE) {
      await this.showLargeDownload(file);
      return;
    }
    await this.download(file);
  }

  async downloadAnyway(): Promise<void> {
    const file = this.largeDownload;
    this.largeDownloadShown = false;
    if (file !== null) {
      await this.download(file);
    }
  }

  async download(file: FileInfo): Promise<void> {
    this.errorMessage = null;
    try {
      const resp = await getDownloadToken(
        this.baseUrl,
        this.objectId,
        this.derivateId,
        this.getPath(file),
        this.token,
      );
      if (!resp.ok) {
        this.errorMessage = `${this.i18n.downloadError} ${await getErrorMessage(resp)}`;
        return;
      }
      const { url } = await resp.json();
      if (new URL(url, window.location.href).origin === window.location.origin) {
        window.location.assign(url);
      } else {
        window.open(url);
      }
    } catch (e) {
      this.errorMessage = `${this.i18n.downloadError} ${e}`;
    }
  }

  async showLargeDownload(file: FileInfo): Promise<void> {
    this.largeDownload = file;
    this.commandTarget = null;
    this.commandCopied = false;
    this.commandError = null;
    this.commandLoading = true;
    this.largeDownloadShown = true;
    try {
      this.commandTarget = await this.createCommandTarget(file);
    } catch (e) {
      this.commandError = `${this.i18n.downloadError} ${e instanceof Error ? e.message : e}`;
    } finally {
      this.commandLoading = false;
    }
  }

  async createCommandTarget(file: FileInfo): Promise<CommandTarget> {
    const path = this.getPath(file);
    if (this.guestReadable) {
      return {
        url: getContentsUrl(this.baseUrl, this.objectId, this.derivateId, path),
        fileName: file.name,
        followRedirect: true,
      };
    }
    const resp = await getDownloadToken(
      this.baseUrl,
      this.objectId,
      this.derivateId,
      path,
      this.token,
    );
    if (!resp.ok) {
      throw new Error(await getErrorMessage(resp));
    }
    const { url } = await resp.json();
    return {
      url: new URL(url, window.location.href).href,
      fileName: file.name,
      followRedirect: false,
    };
  }

  get command(): string | null {
    const target = this.commandTarget;
    if (target === null) {
      return null;
    }
    return getCurlCommand(target.url, target.fileName, target.followRedirect, this.commandShell);
  }

  selectCommandShell(shell: CommandShell): void {
    this.commandShell = shell;
    this.commandCopied = false;
  }

  async copyCommand(): Promise<void> {
    if (this.command !== null) {
      this.commandCopied = await copyToClipboard(this.command);
    }
  }

  getPath(file: FileInfo): string {
    return (file.parentPath !== '') ? `${file.parentPath}/${file.name}` : file.name;
  }

  fileClickedFileTableView(file: FileInfo): void {
    if (file.isDirectory || file.flags.indexOf(FileFlag.ARCHIVE) !== -1) {
      this.directoryPath = this.getPath(file);
      this.onDirectoryChange();
    }
  }
}
</script>

<style>
.mcr-fb-command {
  resize: none;
  word-break: break-all;
}
</style>

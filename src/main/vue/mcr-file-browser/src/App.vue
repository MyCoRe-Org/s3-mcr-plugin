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
  <div id="app" class="mcr-file-browser">
    <div v-if="!loaded" class="text-center my-3">
      <b-spinner :label="i18n.loading"></b-spinner>
    </div>
    <template v-else>
      <div v-for="derivate in storeDerivates" :key="derivate.id" class="file_box">
        <div class="row header">
          <div class="col-12">
            <div class="headline">
              <div class="title">
                <a
                  href="#"
                  class="btn btn-primary btn-sm file_toggle dropdown-toggle"
                  :aria-controls="`mcr-fb-${derivate.id}-files`"
                  :aria-expanded="collapsed[derivate.id] ? 'false' : 'true'"
                  v-on:click.prevent="toggle(derivate)">
                  <span>{{ derivate.title }}</span>
                </a>
              </div>
              <b-dropdown
                v-if="hasActions(derivate)"
                class="float-right options"
                variant="secondary"
                right>
                <template #button-content>
                  <i class="fas fa-cog" aria-hidden="true" /> {{ i18n.actions }}
                </template>
                <b-dropdown-item
                  v-if="canCreate && !createActionInjected"
                  v-on:click="openDialog(derivate, 'mcr-fb-create')">
                  {{ i18n.addStore }}
                </b-dropdown-item>
                <b-dropdown-item
                  v-if="derivate.canManage"
                  v-on:click="openDialog(derivate, 'mcr-fb-settings')">
                  {{ i18n.settings }}
                </b-dropdown-item>
                <b-dropdown-item
                  v-if="derivate.canManage"
                  v-b-tooltip.hover.left="resolveArchivesHint(derivate.id)"
                  class="mcr-fb-resolve-archives"
                  :disabled="!canResolveArchives(derivate.id)"
                  v-on:click="openDialog(derivate, 'mcr-fb-resolve-archives')">
                  {{ i18n.resolveArchives }}
                </b-dropdown-item>
                <b-dropdown-item
                  v-if="derivate.canEdit"
                  :href="`${baseUrl}editor/editor-derivate.xed?derivateid=${derivate.id}`">
                  {{ i18n.manageDerivate }}
                </b-dropdown-item>
                <b-dropdown-item
                  v-if="derivate.canDelete"
                  v-on:click="openDialog(derivate, 'mcr-fb-delete')">
                  {{ i18n.deleteBucket }}
                </b-dropdown-item>
              </b-dropdown>
              <div class="clearfix" />
            </div>
          </div>
        </div>
        <div
          v-show="!collapsed[derivate.id]"
          :id="`mcr-fb-${derivate.id}-files`"
          class="file_box_files">
          <b-alert
            :show="indexStatuses[derivate.id] === 'PENDING'"
            variant="info"
            class="mcr-fb-status d-flex align-items-center small">
            <b-spinner small class="mr-2 flex-shrink-0" /><span>{{ i18n.indexPending }}</span>
          </b-alert>
          <b-alert
            :show="indexStatuses[derivate.id] === 'FAILED'"
            variant="danger"
            class="mcr-fb-status small">
            {{ i18n.indexFailed }}
          </b-alert>
          <b-alert
            :show="isArchivesPending(derivate.id)"
            variant="info"
            class="mcr-fb-status d-flex align-items-center small">
            <b-spinner small class="mr-2 flex-shrink-0" /><span>{{ i18n.archivesPending }}</span>
          </b-alert>
          <b-alert
            :show="archiveStatuses[derivate.id] === 'FAILED'"
            variant="warning"
            class="mcr-fb-status small">
            {{ i18n.archivesFailed }}
          </b-alert>
          <b-alert
            :show="actionErrors[derivate.id] !== undefined"
            variant="danger"
            class="mcr-fb-status small"
            dismissible
            v-on:dismissed="$delete(actionErrors, derivate.id)">
            {{ i18n.resolveArchivesError }} {{ actionErrors[derivate.id] }}
          </b-alert>
          <file-browser-derivate
            :key="`${derivate.id}-${reloadKeys[derivate.id] || 0}`"
            :base-url="baseUrl"
            :object-id="objectId"
            :derivate-id="derivate.id"
            :guest-readable="derivate.guestReadable === true"
            :token="authToken" />
        </div>
      </div>
      <div
        v-if="storeDerivates.length === 0 && canCreate && !createActionInjected"
        class="text-center text-muted my-3">
        <p>{{ i18n.noStores }}</p>
        <b-button variant="primary" size="sm" v-b-modal.mcr-fb-create>
          <i class="fas fa-plus mr-1" aria-hidden="true" />{{ i18n.addStore }}
        </b-button>
      </div>
    </template>

    <store-create-dialog
      v-if="canCreate"
      modal-id="mcr-fb-create"
      :base-url="baseUrl"
      :object-id="objectId"
      :token="authToken"
      v-on:created="reload" />

    <store-settings-dialog
      v-if="current !== null && current.canManage"
      :key="`settings-${current.id}`"
      modal-id="mcr-fb-settings"
      :base-url="baseUrl"
      :object-id="objectId"
      :derivate-id="current.id"
      :title="current.title"
      :index-status="indexStatuses[current.id]"
      :archive-index-status="archiveStatuses[current.id]"
      :token="authToken" />

    <b-modal
      v-if="current !== null && current.canManage"
      id="mcr-fb-resolve-archives"
      :title="i18n.resolveArchives">
      <p>{{ i18n.resolveArchivesModal }}</p>
      <p>{{ i18n.resolveArchivesModalHint }}</p>
      <p class="font-weight-bold mb-0">{{ current.title }}</p>
      <template #modal-footer="{ cancel }">
        <b-button variant="secondary" v-on:click="cancel()">{{ i18n.cancel }}</b-button>
        <b-button variant="primary" v-on:click="confirmResolveArchives">
          {{ i18n.resolveArchives }}
        </b-button>
      </template>
    </b-modal>

    <b-modal
      v-if="current !== null && current.canDelete"
      id="mcr-fb-delete"
      :title="i18n.deleteBucket"
      :busy="deleting"
      ok-variant="danger"
      :ok-title="i18n.deleteBucket"
      :cancel-title="i18n.cancel"
      v-on:show="deleteErrorMessage = null"
      v-on:ok.prevent="removeBucket">
      <b-alert :show="deleteErrorMessage !== null" variant="danger">
        {{ i18n.deleteBucketError }} {{ deleteErrorMessage }}
      </b-alert>
      <p class="mb-0">{{ i18n.deleteBucketModal }}</p>
      <p class="font-weight-bold mb-0">{{ current.title }}</p>
    </b-modal>
  </div>
</template>

<script lang="ts">
import { Component, Prop, Vue } from 'vue-property-decorator';
import {
  BAlert,
  BButton,
  BDropdown,
  BDropdownItem,
  BModal,
  BSpinner,
  VBModal,
  VBTooltip,
} from 'bootstrap-vue';
import FileBrowserDerivate from '@/components/FileBrowserDerivate.vue';
import StoreCreateDialog from '@/components/StoreCreateDialog.vue';
import StoreSettingsDialog from '@/components/StoreSettingsDialog.vue';
import I18n from '@/i18n';
import {
  IndexStatus,
  StoreDerivate,
  StoreInfo,
  Token,
} from '@/model';
import {
  deleteDerivate,
  getErrorMessage,
  getStore,
  loadToken,
  resolveArchives,
} from '@/api/Client';

const INDEX_POLL_INTERVAL = 5000;

const INDEX_POLL_MAX_INTERVAL = 60000;

@Component({
  components: {
    BAlert,
    BButton,
    BDropdown,
    BDropdownItem,
    BModal,
    BSpinner,
    FileBrowserDerivate,
    StoreCreateDialog,
    StoreSettingsDialog,
  },
  directives: {
    'b-modal': VBModal,
    'b-tooltip': VBTooltip,
  },
})
export default class FileBrowser extends Vue {
  @Prop({ default: 'http://localhost:8291/mir/' })
  baseUrl!: string;

  @Prop({ default: 'mir_mods_00000005' })
  objectId!: string;

  @Prop({
    default: '[{"id":"mir_derivate_00000005","title":"Bucket","canEdit":true,"canManage":true,"canDelete":true}]',
  })
  stores!: string;

  @Prop({ type: Boolean, default: false })
  canCreate!: boolean;

  storeDerivates: StoreDerivate[] = [];

  current: StoreDerivate | null = null;

  indexStatuses: Record<string, IndexStatus> = {};

  archiveStatuses: Record<string, IndexStatus> = {};

  resolveArchivesEnabled: Record<string, boolean> = {};

  actionErrors: Record<string, string> = {};

  resolvingArchives: Record<string, boolean> = {};

  token: Token | null = null;

  loaded = false;

  deleting = false;

  deleteErrorMessage: string | null = null;

  reloadKeys: Record<string, number> = {};

  collapsed: Record<string, boolean> = {};

  createActionInjected = false;

  createActionItem: HTMLElement | null = null;

  pollTimer: number | null = null;

  pollFailures = 0;

  destroyed = false;

  i18n: Record<string, string> = {
    loading: '',
    actions: '',
    addStore: '',
    settings: '',
    manageDerivate: '',
    deleteBucket: '',
    deleteBucketError: '',
    deleteBucketModal: '',
    indexPending: '',
    indexFailed: '',
    archivesPending: '',
    archivesFailed: '',
    resolveArchives: '',
    resolveArchivesModal: '',
    resolveArchivesModalHint: '',
    resolveArchivesPending: '',
    resolveArchivesDisabled: '',
    resolveArchivesError: '',
    noStores: '',
    cancel: '',
  };

  get authToken(): Token | undefined {
    return this.token ?? undefined;
  }

  hasActions(derivate: StoreDerivate): boolean {
    return (this.canCreate && !this.createActionInjected)
      || derivate.canEdit || derivate.canManage || derivate.canDelete;
  }

  injectCreateAction(): void {
    const anchor = document.querySelector('li.mir-action-item-add-derivate')
      ?? document.querySelector('li.mir-action-item:last-of-type');
    if (!this.canCreate || anchor === null || anchor.parentElement === null) {
      return;
    }
    const item = document.createElement('li');
    item.className = 'mir-action-item mir-action-item-add-external-store';
    const link = document.createElement('a');
    link.className = 'dropdown-item';
    link.href = '#';
    link.textContent = this.i18n.addStore;
    link.addEventListener('click', (event) => {
      event.preventDefault();
      this.$root.$emit('bv::show::modal', 'mcr-fb-create');
    });
    item.appendChild(link);
    anchor.parentElement.insertBefore(item, anchor.nextSibling);
    this.createActionItem = item;
    this.createActionInjected = true;
  }

  toggle(derivate: StoreDerivate): void {
    this.$set(this.collapsed, derivate.id, !this.collapsed[derivate.id]);
  }

  async openDialog(derivate: StoreDerivate, modalId: string): Promise<void> {
    this.current = derivate;
    await this.$nextTick();
    this.$root.$emit('bv::show::modal', modalId);
  }

  async created(): Promise<void> {
    await I18n.loadToObject(this.i18n);
    this.token = await loadToken(this.baseUrl) ?? null;
    const derivates: StoreDerivate[] = JSON.parse(this.stores || '[]');
    const responses = await Promise.all(derivates
      .map((derivate) => getStore(this.baseUrl, this.objectId, derivate.id, this.authToken)));
    const indexStatuses: Record<string, IndexStatus> = {};
    const archiveStatuses: Record<string, IndexStatus> = {};
    const resolveArchivesEnabled: Record<string, boolean> = {};
    await Promise.all(responses.map(async (response, i) => {
      if (response.ok) {
        const store: StoreInfo = await response.json();
        indexStatuses[derivates[i].id] = store.indexStatus;
        archiveStatuses[derivates[i].id] = store.archiveIndexStatus;
        resolveArchivesEnabled[derivates[i].id] = store.resolveArchivesEnabled !== false;
      }
    }));
    this.indexStatuses = indexStatuses;
    this.archiveStatuses = archiveStatuses;
    this.resolveArchivesEnabled = resolveArchivesEnabled;
    this.storeDerivates = derivates.filter((derivate, i) => responses[i].status !== 404);
    this.current = this.storeDerivates.length > 0 ? this.storeDerivates[0] : null;
    this.injectCreateAction();
    this.loaded = true;
    this.schedulePoll();
  }

  beforeDestroy(): void {
    this.destroyed = true;
    this.createActionItem?.remove();
    if (this.pollTimer !== null) {
      window.clearTimeout(this.pollTimer);
    }
  }

  schedulePoll(): void {
    const pending = Object.keys(this.indexStatuses).filter((id) => this.isPending(id));
    if (this.destroyed || pending.length === 0) {
      return;
    }
    const delay = Math.min(INDEX_POLL_INTERVAL * 2 ** this.pollFailures, INDEX_POLL_MAX_INTERVAL);
    this.pollTimer = window.setTimeout(async () => {
      try {
        await this.pollIndexStatuses(pending);
      } catch (e) {
        this.pollFailures += 1;
      } finally {
        this.schedulePoll();
      }
    }, delay);
  }

  async pollIndexStatuses(pending: string[]): Promise<void> {
    const responses = await Promise.all(pending
      .map((id) => getStore(this.baseUrl, this.objectId, id, this.authToken)));
    let failed = false;
    await Promise.all(responses.map(async (response, i) => {
      if (response.status === 404) {
        this.$delete(this.indexStatuses, pending[i]);
      } else if (!response.ok) {
        failed = true;
      } else {
        const store: StoreInfo = await response.json();
        const changed = store.indexStatus !== this.indexStatuses[pending[i]]
          || store.archiveIndexStatus !== this.archiveStatuses[pending[i]];
        this.$set(this.indexStatuses, pending[i], store.indexStatus);
        this.$set(this.archiveStatuses, pending[i], store.archiveIndexStatus);
        if (changed) {
          this.$set(this.reloadKeys, pending[i], (this.reloadKeys[pending[i]] ?? 0) + 1);
        }
      }
    }));
    this.pollFailures = failed ? this.pollFailures + 1 : 0;
  }

  isPending(id: string): boolean {
    return this.indexStatuses[id] === IndexStatus.PENDING
      || this.archiveStatuses[id] === IndexStatus.PENDING;
  }

  isArchivesPending(id: string): boolean {
    return this.indexStatuses[id] === IndexStatus.READY
      && this.archiveStatuses[id] === IndexStatus.PENDING;
  }

  canResolveArchives(id: string): boolean {
    return this.resolveArchivesEnabled[id] !== false && !this.isPending(id)
      && this.resolvingArchives[id] !== true;
  }

  resolveArchivesHint(id: string): string {
    if (this.resolveArchivesEnabled[id] === false) {
      return this.i18n.resolveArchivesDisabled;
    }
    return this.isPending(id) ? this.i18n.resolveArchivesPending : '';
  }

  async confirmResolveArchives(): Promise<void> {
    this.$root.$emit('bv::hide::modal', 'mcr-fb-resolve-archives');
    if (this.current !== null) {
      await this.startResolveArchives(this.current);
    }
  }

  async startResolveArchives(derivate: StoreDerivate): Promise<void> {
    if (this.resolvingArchives[derivate.id] === true) {
      return;
    }
    this.$set(this.resolvingArchives, derivate.id, true);
    this.$delete(this.actionErrors, derivate.id);
    try {
      const response = await resolveArchives(
        this.baseUrl,
        this.objectId,
        derivate.id,
        this.authToken,
      );
      if (!response.ok) {
        this.$set(this.actionErrors, derivate.id, await getErrorMessage(response));
        return;
      }
    } catch (e) {
      this.$set(this.actionErrors, derivate.id, String(e));
      return;
    } finally {
      this.$delete(this.resolvingArchives, derivate.id);
    }
    const wasPolling = Object.keys(this.indexStatuses).some((id) => this.isPending(id));
    this.$set(this.archiveStatuses, derivate.id, IndexStatus.PENDING);
    if (!wasPolling) {
      this.schedulePoll();
    }
  }

  reload(): void {
    window.location.reload();
  }

  async removeBucket(): Promise<void> {
    if (this.current === null || this.deleting) {
      return;
    }
    this.deleting = true;
    this.deleteErrorMessage = null;
    try {
      const response = await deleteDerivate(
        this.baseUrl,
        this.objectId,
        this.current.id,
        this.authToken,
      );
      if (response.ok) {
        this.reload();
      } else {
        this.deleteErrorMessage = await getErrorMessage(response);
      }
    } catch (e) {
      this.deleteErrorMessage = String(e);
    } finally {
      this.deleting = false;
    }
  }
}
</script>

<style scoped>
.mcr-file-browser .card-header .custom-select {
  max-width: 100%;
}
</style>

<style>
[id^="mcr-fb-"][id$="___BV_modal_backdrop_"] {
  opacity: 0.5;
}

.mcr-file-browser .b-dropdown .dropdown-menu:focus {
  outline: none;
}

.mcr-file-browser .alert.mcr-fb-status {
  margin: 0.5rem 0;
  padding: 0.5rem 0.75rem;
}

.mcr-file-browser .alert-dismissible.mcr-fb-status {
  padding-right: 3rem;
}

.mcr-file-browser .alert-dismissible.mcr-fb-status .close {
  padding: 0.5rem 0.75rem;
}
</style>

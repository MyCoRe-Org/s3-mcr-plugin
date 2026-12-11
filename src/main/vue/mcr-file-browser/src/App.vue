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
    <template v-else-if="current !== null || canCreate">
      <h3>{{ i18n.headline }}</h3>
      <div class="card mb-3">
        <div class="card-header d-flex align-items-center py-2">
          <div class="flex-grow-1 mr-2 text-truncate">
            <template v-if="storeDerivates.length > 1">
              <label class="sr-only" for="mcr-fb-store">{{ i18n.selectStore }}</label>
              <select id="mcr-fb-store" v-model="current" class="custom-select custom-select-sm">
                <option v-for="derivate in storeDerivates" :value="derivate" :key="derivate.id">
                  {{ derivate.title }}
                </option>
              </select>
            </template>
            <strong v-else-if="current !== null">{{ current.title }}</strong>
          </div>
          <b-dropdown
            v-if="hasActions"
            variant="link"
            size="sm"
            right
            toggle-class="text-decoration-none p-0">
            <template #button-content>
              <i class="fas fa-cog mr-1" aria-hidden="true" />{{ i18n.actions }}
            </template>
            <b-dropdown-item v-if="canCreate" v-b-modal.mcr-fb-create>
              <i class="fas fa-plus fa-fw mr-1" aria-hidden="true" />{{ i18n.addBucket }}
            </b-dropdown-item>
            <template v-if="current !== null">
              <b-dropdown-item v-if="current.canManage" v-b-modal.mcr-fb-settings>
                <i class="fas fa-sliders-h fa-fw mr-1" aria-hidden="true" />{{ i18n.settings }}
              </b-dropdown-item>
              <b-dropdown-item v-if="current.canEdit"
                :href="`${baseUrl}editor/editor-derivate.xed?derivateid=${current.id}`">
                <i class="fas fa-pen fa-fw mr-1" aria-hidden="true" />{{ i18n.manageDerivate }}
              </b-dropdown-item>
              <b-dropdown-divider v-if="current.canDelete" />
              <b-dropdown-item v-if="current.canDelete" v-b-modal.mcr-fb-delete>
                <i class="fas fa-trash fa-fw mr-1" aria-hidden="true" />{{ i18n.deleteBucket }}
              </b-dropdown-item>
            </template>
          </b-dropdown>
        </div>
        <div v-if="current !== null" class="card-body p-0">
          <b-alert :show="indexStatus === 'PENDING'" variant="info" class="m-2">
            <b-spinner small class="mr-2" />{{ i18n.indexPending }}
          </b-alert>
          <b-alert :show="indexStatus === 'FAILED'" variant="danger" class="m-2">
            {{ i18n.indexFailed }}
          </b-alert>
          <file-browser-derivate :key="`${current.id}-${reloadKey}`"
                                 :base-url="baseUrl"
                                 :object-id="objectId"
                                 :derivate-id="current.id"
                                 :token="token"
          />
        </div>
        <div v-else class="card-body text-center text-muted">
          <p>{{ i18n.noStores }}</p>
          <b-button variant="primary" size="sm" v-b-modal.mcr-fb-create>
            <i class="fas fa-plus mr-1" aria-hidden="true" />{{ i18n.addBucket }}
          </b-button>
        </div>
      </div>
    </template>

    <store-create-dialog
      v-if="canCreate"
      modal-id="mcr-fb-create"
      :base-url="baseUrl"
      :object-id="objectId"
      :token="token"
      v-on:created="reload" />

    <store-settings-dialog
      v-if="current !== null && current.canManage"
      :key="`settings-${current.id}`"
      modal-id="mcr-fb-settings"
      :base-url="baseUrl"
      :object-id="objectId"
      :derivate-id="current.id"
      :token="token" />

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
  BDropdownDivider,
  BDropdownItem,
  BModal,
  BSpinner,
  VBModal,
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
} from '@/api/Client';

const INDEX_POLL_INTERVAL = 5000;

@Component({
  components: {
    BAlert,
    BButton,
    BDropdown,
    BDropdownDivider,
    BDropdownItem,
    BModal,
    BSpinner,
    FileBrowserDerivate,
    StoreCreateDialog,
    StoreSettingsDialog,
  },
  directives: {
    'b-modal': VBModal,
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

  token?: Token;

  loaded = false;

  deleting = false;

  deleteErrorMessage: string | null = null;

  reloadKey = 0;

  pollTimer: number | null = null;

  i18n: Record<string, string> = {
    headline: '',
    loading: '',
    actions: '',
    selectStore: '',
    addBucket: '',
    settings: '',
    manageDerivate: '',
    deleteBucket: '',
    deleteBucketError: '',
    deleteBucketModal: '',
    indexPending: '',
    indexFailed: '',
    noStores: '',
    cancel: '',
  };

  get indexStatus(): IndexStatus | null {
    return this.current === null ? null : this.indexStatuses[this.current.id] ?? null;
  }

  get hasActions(): boolean {
    const { current } = this;
    return this.canCreate
      || (current !== null && (current.canEdit || current.canManage || current.canDelete));
  }

  async created(): Promise<void> {
    await I18n.loadToObject(this.i18n);
    this.token = await loadToken(this.baseUrl);
    const derivates: StoreDerivate[] = JSON.parse(this.stores || '[]');
    const responses = await Promise.all(derivates
      .map((derivate) => getStore(this.baseUrl, this.objectId, derivate.id, this.token)));
    const indexStatuses: Record<string, IndexStatus> = {};
    await Promise.all(responses.map(async (response, i) => {
      if (response.ok) {
        const store: StoreInfo = await response.json();
        indexStatuses[derivates[i].id] = store.indexStatus;
      }
    }));
    this.indexStatuses = indexStatuses;
    this.storeDerivates = derivates.filter((derivate, i) => responses[i].status !== 404);
    this.current = this.storeDerivates.length > 0 ? this.storeDerivates[0] : null;
    this.loaded = true;
    this.schedulePoll();
  }

  beforeDestroy(): void {
    if (this.pollTimer !== null) {
      window.clearTimeout(this.pollTimer);
    }
  }

  schedulePoll(): void {
    const pending = Object.keys(this.indexStatuses)
      .filter((id) => this.indexStatuses[id] === IndexStatus.PENDING);
    if (pending.length === 0) {
      return;
    }
    this.pollTimer = window.setTimeout(async () => {
      const responses = await Promise.all(pending
        .map((id) => getStore(this.baseUrl, this.objectId, id, this.token)));
      await Promise.all(responses.map(async (response, i) => {
        if (response.ok) {
          const store: StoreInfo = await response.json();
          if (store.indexStatus !== IndexStatus.PENDING) {
            this.$set(this.indexStatuses, pending[i], store.indexStatus);
            if (this.current !== null && this.current.id === pending[i]) {
              this.reloadKey += 1;
            }
          }
        }
      }));
      this.schedulePoll();
    }, INDEX_POLL_INTERVAL);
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
        this.token,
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
</style>

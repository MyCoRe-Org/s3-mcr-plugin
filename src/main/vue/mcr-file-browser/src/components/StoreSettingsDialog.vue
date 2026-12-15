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
  <b-modal
    :id="modalId"
    size="lg"
    body-class="mcr-store-settings-body"
    scrollable
    v-on:show="load">
    <template #modal-header="{ close }">
      <div class="text-truncate">
        <div class="d-flex align-items-center">
          <h5 class="modal-title mb-0 text-truncate">{{ title || i18n.settings }}</h5>
          <template v-if="store">
            <span
              v-b-tooltip.hover.bottom
              class="badge ml-2 order-2 mcr-store-index-status"
              :class="statusClass"
              :title="i18n.indexStatusHelp">
              {{ i18n.indexStatus }}: {{ i18n[`indexStatus${store.indexStatus}`] }}
            </span>
            <span
              v-if="showArchiveStatus"
              v-b-tooltip.hover.bottom
              class="badge ml-2 order-3 mcr-store-archive-index-status"
              :class="archiveStatusClass"
              :title="i18n.archiveIndexStatusHelp">
              {{ i18n.archiveIndexStatus }}: {{ archiveStatusLabel }}
            </span>
          </template>
        </div>
        <small class="text-muted">
          <i class="fas fa-database mr-1" aria-hidden="true" />
          <template v-if="store">{{ typeLabel }} · </template>{{ derivateId }}
        </small>
      </div>
      <button
        type="button"
        class="close"
        :aria-label="i18n.close"
        v-on:click="close()">
        <span aria-hidden="true">&times;</span>
      </button>
    </template>
    <div v-if="loading" class="text-center my-3">
      <b-spinner :label="i18n.loading" />
    </div>
    <template v-else>
      <b-alert :show="errorMessage !== null" variant="danger">{{ errorMessage }}</b-alert>
      <b-alert
        :show="successMessage !== null"
        variant="success"
        dismissible
        v-on:dismissed="successMessage = null">
        {{ successMessage }}
      </b-alert>

      <div class="card shadow-sm mb-3">
        <div class="card-header bg-white d-flex align-items-center">
          <strong>
            <i class="fas fa-plug text-muted mr-2" aria-hidden="true" />{{ i18n.connection }}
          </strong>
          <b-button
            v-if="!editing"
            variant="outline-primary"
            size="sm"
            class="ml-auto"
            :disabled="!canEditSettings"
            v-on:click="editing = true">
            <i class="fas fa-pen mr-1" aria-hidden="true" />{{ i18n.editSettings }}
          </b-button>
        </div>
        <div v-if="!editing" class="card-body py-2">
          <dl v-if="settings" class="mb-0">
            <div
              v-for="(field, index) in settingFields"
              :key="field"
              class="d-sm-flex py-1"
              :class="{ 'border-bottom': index < settingFields.length - 1 }">
              <dt class="font-weight-normal text-muted mcr-store-settings-label">
                {{ i18n[field] }}
              </dt>
              <dd class="mb-0 text-break">{{ formatSetting(field) }}</dd>
            </div>
          </dl>
          <p v-if="!canEditSettings" class="text-muted small my-1">{{ i18n.settingsNotReady }}</p>
        </div>
        <form
          v-else
          :id="`${modalId}-form`"
          class="card-body"
          novalidate
          v-on:submit.prevent="saveSettings">
          <s3-settings-fields
            ref="fields"
            :id-prefix="modalId"
            :initial="formSettings"
            secret-key-hint />
          <div class="d-flex justify-content-end">
            <span v-if="saving" class="text-muted mr-auto align-self-center">
              <b-spinner small class="mr-1" />{{ i18n.testingConnection }}
            </span>
            <b-button
              variant="secondary"
              class="mr-2"
              :disabled="saving"
              v-on:click="editing = false">
              {{ i18n.cancel }}
            </b-button>
            <b-button variant="primary" type="submit" :disabled="saving">{{ i18n.save }}</b-button>
          </div>
        </form>
      </div>

      <div v-if="store" class="card shadow-sm">
        <div class="card-header bg-white">
          <strong>
            <i class="fas fa-download text-muted mr-2" aria-hidden="true" />{{ i18n.downloadProxy }}
          </strong>
        </div>
        <div class="card-body">
          <div class="form-row align-items-center">
            <div class="col-sm-8 mb-2 mb-sm-0">
              <label class="sr-only" :for="`${modalId}-downloadProxy`">
                {{ i18n.downloadProxy }}
              </label>
              <select
                :id="`${modalId}-downloadProxy`"
                v-model="downloadProxy"
                class="custom-select"
                :aria-describedby="`${modalId}-downloadProxy-help`">
                <option :value="null">{{ i18n.noDownloadProxy }}</option>
                <option v-for="proxy in proxyOptions" :key="proxy" :value="proxy">
                  {{ proxy }}
                </option>
              </select>
            </div>
            <div class="col-sm-4">
              <b-button
                variant="outline-primary"
                block
                :disabled="savingProxy || downloadProxy === store.downloadProxy"
                v-on:click="saveDownloadProxy">
                <b-spinner v-if="savingProxy" small class="mr-1" />{{ i18n.save }}
              </b-button>
            </div>
          </div>
          <small :id="`${modalId}-downloadProxy-help`" class="form-text text-muted">
            {{ i18n.helpDownloadProxy }}
          </small>
        </div>
      </div>
    </template>
    <template #modal-footer="{ close }">
      <b-button variant="secondary" v-on:click="close()">{{ i18n.close }}</b-button>
    </template>
  </b-modal>
</template>

<script lang="ts">
import {
  Component, Prop, Vue, Watch,
} from 'vue-property-decorator';
import {
  BAlert,
  BButton,
  BModal,
  BSpinner,
  VBTooltip,
} from 'bootstrap-vue';
import I18n from '@/i18n';
import S3SettingsFields from '@/components/S3SettingsFields.vue';
import {
  DownloadProxy,
  IndexStatus,
  newS3BucketSettings,
  S3BucketSettings,
  StoreInfo,
  Token,
} from '@/model';
import {
  getDownloadProxies,
  getErrorMessage,
  getStore,
  getStoreSettings,
  updateDownloadProxy,
  updateStoreSettings,
} from '@/api/Client';

type SettingField = 'protocol' | 'endpoint' | 'bucket' | 'directory' | 'accessKey' | 'signingRegion'
  | 'pathStyleAccess';

@Component({
  components: {
    BAlert,
    BButton,
    BModal,
    BSpinner,
    S3SettingsFields,
  },
  directives: {
    'b-tooltip': VBTooltip,
  },
})
export default class StoreSettingsDialog extends Vue {
  @Prop({ required: true })
  modalId!: string;

  @Prop({ required: true })
  baseUrl!: string;

  @Prop({ required: true })
  objectId!: string;

  @Prop({ required: true })
  derivateId!: string;

  @Prop({ required: false })
  token?: Token;

  @Prop({ default: '' })
  title!: string;

  @Prop({ required: false })
  indexStatus?: IndexStatus;

  @Prop({ required: false })
  archiveIndexStatus?: IndexStatus;

  store: StoreInfo | null = null;

  settings: S3BucketSettings | null = null;

  downloadProxy: string | null = null;

  downloadProxies: string[] = [];

  loading = false;

  editing = false;

  saving = false;

  savingProxy = false;

  errorMessage: string | null = null;

  successMessage: string | null = null;

  settingFields: SettingField[] = ['protocol', 'endpoint', 'bucket', 'directory', 'accessKey', 'signingRegion',
    'pathStyleAccess'];

  i18n: Record<string, string> = {
    settings: '',
    close: '',
    loading: '',
    indexStatus: '',
    indexStatusPENDING: '',
    indexStatusREADY: '',
    indexStatusFAILED: '',
    indexStatusHelp: '',
    archiveIndexStatus: '',
    archiveIndexStatusPENDING: '',
    archiveIndexStatusREADY: '',
    archiveIndexStatusFAILED: '',
    archiveIndexStatusHelp: '',
    connection: '',
    protocol: '',
    endpoint: '',
    bucket: '',
    directory: '',
    accessKey: '',
    signingRegion: '',
    pathStyleAccess: '',
    yes: '',
    no: '',
    notSet: '',
    editSettings: '',
    settingsNotReady: '',
    settingsSaved: '',
    downloadProxy: '',
    noDownloadProxy: '',
    helpDownloadProxy: '',
    downloadProxySaved: '',
    testingConnection: '',
    save: '',
    cancel: '',
  };

  async created(): Promise<void> {
    await I18n.loadToObject(this.i18n);
  }

  get canEditSettings(): boolean {
    return this.store !== null && this.store.indexStatus === IndexStatus.READY
      && this.store.archiveIndexStatus !== IndexStatus.PENDING;
  }

  @Watch('indexStatus')
  onIndexStatusChange(status?: IndexStatus): void {
    if (this.store !== null && status !== undefined) {
      this.store.indexStatus = status;
    }
  }

  @Watch('archiveIndexStatus')
  onArchiveIndexStatusChange(status?: IndexStatus): void {
    if (this.store !== null && status !== undefined) {
      this.store.archiveIndexStatus = status;
    }
  }

  get formSettings(): S3BucketSettings {
    return this.settings ?? newS3BucketSettings();
  }

  get statusClass(): string {
    switch (this.store?.indexStatus) {
      case IndexStatus.READY:
        return 'badge-success';
      case IndexStatus.FAILED:
        return 'badge-danger';
      default:
        return 'badge-info';
    }
  }

  get showArchiveStatus(): boolean {
    return this.store?.archiveIndexStatus === IndexStatus.PENDING
      || this.store?.archiveIndexStatus === IndexStatus.FAILED;
  }

  get archiveStatusLabel(): string {
    return this.i18n[`archiveIndexStatus${this.store?.archiveIndexStatus}`];
  }

  get archiveStatusClass(): string {
    return this.store?.archiveIndexStatus === IndexStatus.FAILED ? 'badge-warning' : 'badge-info';
  }

  get proxyOptions(): string[] {
    const current = this.store?.downloadProxy;
    return current && !this.downloadProxies.includes(current)
      ? [...this.downloadProxies, current] : this.downloadProxies;
  }

  get typeLabel(): string {
    return this.store?.type.toUpperCase() ?? '';
  }

  formatSetting(field: SettingField): string {
    const value = this.settings?.[field];
    if (field === 'accessKey' && typeof value === 'string' && value.length > 8) {
      return `${value.slice(0, 4)}••••${value.slice(-4)}`;
    }
    if (typeof value === 'boolean') {
      return value ? this.i18n.yes : this.i18n.no;
    }
    return value === undefined || value === null || value === '' ? this.i18n.notSet : value;
  }

  async load(): Promise<void> {
    this.loading = true;
    this.editing = false;
    this.errorMessage = null;
    this.successMessage = null;
    this.store = null;
    this.settings = null;
    try {
      const [storeResponse, settingsResponse, proxiesResponse] = await Promise.all([
        getStore(this.baseUrl, this.objectId, this.derivateId, this.token),
        getStoreSettings(this.baseUrl, this.objectId, this.derivateId, this.token),
        getDownloadProxies(this.baseUrl, this.token),
      ]);
      if (storeResponse.ok) {
        this.store = await storeResponse.json();
        this.downloadProxy = this.store?.downloadProxy ?? null;
      } else {
        this.errorMessage = await getErrorMessage(storeResponse);
      }
      if (settingsResponse.ok) {
        const settings: Partial<S3BucketSettings> = await settingsResponse.json();
        this.settings = newS3BucketSettings({
          ...settings,
          pathStyleAccess: settings.pathStyleAccess ?? false,
        });
      } else if (this.errorMessage === null) {
        this.errorMessage = await getErrorMessage(settingsResponse);
      }
      if (proxiesResponse.ok) {
        const proxies: DownloadProxy[] = await proxiesResponse.json();
        this.downloadProxies = proxies.map((proxy) => proxy.id);
      }
    } catch (e) {
      this.errorMessage = String(e);
    } finally {
      this.loading = false;
    }
  }

  async saveSettings(): Promise<void> {
    const fields = this.$refs.fields as S3SettingsFields;
    if (this.saving || !fields.validate()) {
      return;
    }
    const settings = fields.getSettings();
    this.saving = true;
    this.errorMessage = null;
    try {
      const response = await updateStoreSettings(
        this.baseUrl,
        this.objectId,
        this.derivateId,
        settings,
        this.token,
      );
      if (response.ok) {
        this.settings = { ...settings, secretKey: '' };
        this.editing = false;
        this.successMessage = this.i18n.settingsSaved;
      } else {
        this.errorMessage = await getErrorMessage(response);
      }
    } catch (e) {
      this.errorMessage = String(e);
    } finally {
      this.saving = false;
    }
  }

  async saveDownloadProxy(): Promise<void> {
    if (this.store === null) {
      return;
    }
    this.savingProxy = true;
    this.errorMessage = null;
    try {
      const response = await updateDownloadProxy(
        this.baseUrl,
        this.objectId,
        this.derivateId,
        this.downloadProxy,
        this.token,
      );
      if (response.ok) {
        this.store = { ...this.store, downloadProxy: this.downloadProxy };
        this.successMessage = this.i18n.downloadProxySaved;
      } else {
        this.errorMessage = await getErrorMessage(response);
      }
    } catch (e) {
      this.errorMessage = String(e);
    } finally {
      this.savingProxy = false;
    }
  }
}
</script>

<style>
.mcr-store-settings-body {
  background-color: #f4f6f8;
}

.mcr-store-settings-label {
  flex: 0 0 40%;
}
</style>

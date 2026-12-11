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
  <b-modal :id="modalId" :title="i18n.settings" size="lg" hide-footer v-on:show="load">
    <div v-if="loading" class="text-center my-3">
      <b-spinner :label="i18n.loading" />
    </div>
    <template v-else>
      <b-alert :show="errorMessage !== null" variant="danger">{{ errorMessage }}</b-alert>
      <b-alert :show="successMessage !== null" variant="success" dismissible
        v-on:dismissed="successMessage = null">
        {{ successMessage }}
      </b-alert>
      <dl v-if="store" class="row mb-0">
        <dt class="col-sm-4">{{ i18n.storeType }}</dt>
        <dd class="col-sm-8">{{ store.type }}</dd>
        <dt class="col-sm-4">{{ i18n.indexStatus }}</dt>
        <dd class="col-sm-8">
          <span class="badge" :class="statusClass">
            {{ i18n[`indexStatus${store.indexStatus}`] }}
          </span>
        </dd>
      </dl>

      <h5 class="mt-3">{{ i18n.connection }}</h5>
      <template v-if="!editing">
        <dl v-if="settings" class="row mb-2">
          <template v-for="field in settingFields">
            <dt :key="`${field}-label`" class="col-sm-4">{{ i18n[field] }}</dt>
            <dd :key="`${field}-value`" class="col-sm-8 text-break">{{ formatSetting(field) }}</dd>
          </template>
        </dl>
        <p v-if="!canEditSettings" class="text-muted small">{{ i18n.settingsNotReady }}</p>
        <b-button
          variant="outline-primary"
          size="sm"
          :disabled="!canEditSettings"
          v-on:click="editing = true">
          {{ i18n.editSettings }}
        </b-button>
      </template>
      <form v-else :id="`${modalId}-form`" novalidate v-on:submit.prevent="saveSettings">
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

      <template v-if="store">
        <h5 class="mt-4">{{ i18n.downloadProxy }}</h5>
        <div class="form-row align-items-end">
          <div class="col-sm-8 form-group mb-sm-0">
            <label class="sr-only" :for="`${modalId}-downloadProxy`">
              {{ i18n.downloadProxy }}
            </label>
            <select :id="`${modalId}-downloadProxy`" v-model="downloadProxy" class="custom-select"
              :aria-describedby="`${modalId}-downloadProxy-help`">
              <option :value="null">{{ i18n.noDownloadProxy }}</option>
              <option v-for="proxy in proxyOptions" :key="proxy" :value="proxy">{{ proxy }}</option>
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
      </template>
    </template>
  </b-modal>
</template>

<script lang="ts">
import { Component, Prop, Vue } from 'vue-property-decorator';
import {
  BAlert,
  BButton,
  BModal,
  BSpinner,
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
    loading: '',
    storeType: '',
    indexStatus: '',
    indexStatusPENDING: '',
    indexStatusREADY: '',
    indexStatusFAILED: '',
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
    return this.store !== null && this.store.indexStatus === IndexStatus.READY;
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

  get proxyOptions(): string[] {
    const current = this.store?.downloadProxy;
    return current && !this.downloadProxies.includes(current)
      ? [...this.downloadProxies, current] : this.downloadProxies;
  }

  formatSetting(field: SettingField): string {
    const value = this.settings?.[field];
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

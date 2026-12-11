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
    :title="i18n.addStore"
    size="lg"
    :busy="saving"
    header-class="border-bottom-0 pb-0"
    no-close-on-backdrop
    v-on:show="reset">
    <ul class="nav nav-tabs mx-n3 px-3 mt-n2 mb-3" role="tablist">
      <li v-for="type in storeTypes" :key="type.id" class="nav-item">
        <a
          href="#"
          class="nav-link"
          :class="{ active: type.id === storeType }"
          role="tab"
          :aria-selected="type.id === storeType ? 'true' : 'false'"
          v-on:click.prevent="storeType = type.id">
          <i class="fas fa-database mr-1" aria-hidden="true" />{{ type.label }}
        </a>
      </li>
    </ul>
    <p class="text-muted small">{{ i18n[`storeTypeDescription_${storeType}`] }}</p>
    <b-alert :show="errorMessage !== null" variant="danger">
      {{ i18n.addBucketError }} {{ errorMessage }}
    </b-alert>
    <form :id="`${modalId}-form`" novalidate v-on:submit.prevent="save">
      <div class="form-group">
        <label :for="`${modalId}-title`">{{ i18n.title }}</label>
        <input
          :id="`${modalId}-title`"
          v-model="title"
          class="form-control"
          type="text"
          autocomplete="off"
          :aria-describedby="`${modalId}-title-help`">
        <small :id="`${modalId}-title-help`" class="form-text text-muted">
          {{ i18n.helpTitle }}
        </small>
      </div>
      <s3-settings-fields ref="fields" :key="formKey" :id-prefix="modalId" />
      <div v-if="downloadProxies.length > 0" class="form-group mb-0">
        <label :for="`${modalId}-downloadProxy`">{{ i18n.downloadProxy }}</label>
        <select :id="`${modalId}-downloadProxy`" v-model="downloadProxy" class="custom-select"
          :aria-describedby="`${modalId}-downloadProxy-help`">
          <option :value="null">{{ i18n.noDownloadProxy }}</option>
          <option v-for="proxy in downloadProxies" :key="proxy" :value="proxy">{{ proxy }}</option>
        </select>
        <small :id="`${modalId}-downloadProxy-help`" class="form-text text-muted">
          {{ i18n.helpDownloadProxy }}
        </small>
      </div>
      <button type="submit" class="d-none" tabindex="-1" aria-hidden="true"></button>
    </form>
    <template #modal-footer="{ cancel }">
      <span v-if="saving" class="text-muted mr-auto">
        <b-spinner small class="mr-1" />{{ i18n.testingConnection }}
      </span>
      <b-button variant="secondary" :disabled="saving" v-on:click="cancel()">
        {{ i18n.cancel }}
      </b-button>
      <b-button variant="primary" type="submit" :form="`${modalId}-form`" :disabled="saving">
        {{ i18n.add }}
      </b-button>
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
import { DownloadProxy, Token } from '@/model';
import { createS3Store, getDownloadProxies, getErrorMessage } from '@/api/Client';

const STORE_TYPES = [{ id: 's3', label: 'S3' }];

@Component({
  components: {
    BAlert,
    BButton,
    BModal,
    BSpinner,
    S3SettingsFields,
  },
})
export default class StoreCreateDialog extends Vue {
  @Prop({ required: true })
  modalId!: string;

  @Prop({ required: true })
  baseUrl!: string;

  @Prop({ required: true })
  objectId!: string;

  @Prop({ required: false })
  token?: Token;

  title = '';

  downloadProxy: string | null = null;

  downloadProxies: string[] = [];

  errorMessage: string | null = null;

  saving = false;

  formKey = 0;

  storeTypes = STORE_TYPES;

  storeType = STORE_TYPES[0].id;

  i18n: Record<string, string> = {
    addStore: '',
    add: '',
    storeTypeDescription_s3: '',
    addBucketError: '',
    title: '',
    helpTitle: '',
    downloadProxy: '',
    noDownloadProxy: '',
    helpDownloadProxy: '',
    testingConnection: '',
    cancel: '',
  };

  async created(): Promise<void> {
    await I18n.loadToObject(this.i18n);
  }

  async reset(): Promise<void> {
    this.title = '';
    this.downloadProxy = null;
    this.errorMessage = null;
    this.formKey += 1;
    this.downloadProxies = [];
    try {
      const response = await getDownloadProxies(this.baseUrl, this.token);
      if (response.ok) {
        const proxies: DownloadProxy[] = await response.json();
        this.downloadProxies = proxies.map((proxy) => proxy.id);
      }
    } catch (e) {
      this.downloadProxies = [];
    }
  }

  async save(): Promise<void> {
    const fields = this.$refs.fields as S3SettingsFields;
    if (this.saving || !fields.validate()) {
      return;
    }
    const settings = fields.getSettings();
    const title = this.title.trim() !== '' ? this.title.trim() : settings.bucket;
    this.saving = true;
    this.errorMessage = null;
    try {
      const response = await createS3Store(
        this.baseUrl,
        this.objectId,
        settings,
        this.downloadProxy,
        title,
        this.token,
      );
      if (response.ok) {
        this.$emit('created');
      } else {
        this.errorMessage = await getErrorMessage(response);
      }
    } catch (e) {
      this.errorMessage = String(e);
    } finally {
      this.saving = false;
    }
  }
}
</script>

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
  <div class="mcr-s3-settings-fields">
    <div class="form-row">
      <div class="form-group col-sm-3">
        <label :for="id('protocol')">{{ i18n.protocol }}</label>
        <select :id="id('protocol')" v-model="settings.protocol" class="custom-select"
          :class="state('protocol')">
          <option value="https">https</option>
          <option value="http">http</option>
        </select>
      </div>
      <div class="form-group col-sm-9">
        <label :for="id('endpoint')">{{ i18n.endpoint }}</label>
        <input
          :id="id('endpoint')"
          v-model="settings.endpoint"
          class="form-control"
          :class="state('endpoint')"
          type="text"
          autocomplete="off"
          placeholder="s3.example.org"
          :aria-describedby="id('endpoint-help')"
          v-on:blur="normalizeEndpoint">
        <small :id="id('endpoint-help')" class="form-text text-muted">
          {{ i18n.helpEndpoint }}
        </small>
        <div class="invalid-feedback">{{ i18n.validationEndpointFail }}</div>
      </div>
    </div>
    <div class="form-row">
      <div class="form-group col-sm-6">
        <label :for="id('bucket')">{{ i18n.bucket }}</label>
        <input
          :id="id('bucket')"
          v-model="settings.bucket"
          class="form-control"
          :class="state('bucket')"
          type="text"
          autocomplete="off">
        <div class="invalid-feedback">{{ i18n.validationBucketFail }}</div>
      </div>
      <div class="form-group col-sm-6">
        <label :for="id('directory')">{{ i18n.directory }}</label>
        <input :id="id('directory')" v-model="settings.directory" class="form-control" type="text"
          autocomplete="off" :aria-describedby="id('directory-help')">
        <small :id="id('directory-help')" class="form-text text-muted">
          {{ i18n.helpDirectory }}
        </small>
      </div>
    </div>
    <div class="form-row">
      <div class="form-group col-sm-6">
        <label :for="id('accessKey')">{{ i18n.accessKey }}</label>
        <input
          :id="id('accessKey')"
          v-model="settings.accessKey"
          class="form-control"
          :class="state('accessKey')"
          type="text"
          autocomplete="off">
        <div class="invalid-feedback">{{ i18n.validationAccessKeyFail }}</div>
      </div>
      <div class="form-group col-sm-6">
        <label :for="id('secretKey')">{{ i18n.secretKey }}</label>
        <input
          :id="id('secretKey')"
          v-model="settings.secretKey"
          class="form-control"
          :class="state('secretKey')"
          type="password"
          autocomplete="new-password"
          :aria-describedby="id('secretKey-help')">
        <small v-if="secretKeyHint" :id="id('secretKey-help')" class="form-text text-muted">
          {{ i18n.helpSecretKeyAgain }}
        </small>
        <div class="invalid-feedback">{{ i18n.validationSecretKeyFail }}</div>
      </div>
    </div>
    <details class="mb-3" :open="hasAdvancedSettings">
      <summary>{{ i18n.advancedSettings }}</summary>
      <div class="form-row mt-2">
        <div class="form-group col-sm-6">
          <label :for="id('signingRegion')">{{ i18n.signingRegion }}</label>
          <input
            :id="id('signingRegion')"
            v-model="settings.signingRegion"
            class="form-control"
            type="text"
            autocomplete="off"
            placeholder="us-east-1"
            :aria-describedby="id('signingRegion-help')">
          <small :id="id('signingRegion-help')" class="form-text text-muted">
            {{ i18n.helpSigningRegion }}
          </small>
        </div>
        <div class="form-group col-sm-6">
          <div class="custom-control custom-checkbox mt-sm-4">
            <input
              :id="id('pathStyleAccess')"
              v-model="settings.pathStyleAccess"
              class="custom-control-input"
              type="checkbox"
              :aria-describedby="id('pathStyleAccess-help')">
            <label class="custom-control-label" :for="id('pathStyleAccess')">
              {{ i18n.pathStyleAccess }}
            </label>
          </div>
          <small :id="id('pathStyleAccess-help')" class="form-text text-muted">
            {{ i18n.helpPathStyleAccess }}
          </small>
        </div>
      </div>
    </details>
  </div>
</template>

<script lang="ts">
import { Component, Prop, Vue } from 'vue-property-decorator';
import I18n from '@/i18n';
import { newS3BucketSettings, S3BucketSettings } from '@/model';

type RequiredField = 'protocol' | 'endpoint' | 'bucket' | 'accessKey' | 'secretKey';

const REQUIRED_FIELDS: RequiredField[] = ['protocol', 'endpoint', 'bucket', 'accessKey', 'secretKey'];

@Component
export default class S3SettingsFields extends Vue {
  @Prop({ required: true })
  idPrefix!: string;

  @Prop({ default: () => newS3BucketSettings() })
  initial!: S3BucketSettings;

  @Prop({ type: Boolean, default: false })
  secretKeyHint!: boolean;

  settings: S3BucketSettings = newS3BucketSettings();

  validated = false;

  i18n: Record<string, string> = {
    protocol: '',
    endpoint: '',
    bucket: '',
    directory: '',
    accessKey: '',
    secretKey: '',
    signingRegion: '',
    pathStyleAccess: '',
    advancedSettings: '',
    helpEndpoint: '',
    helpDirectory: '',
    helpSecretKeyAgain: '',
    helpSigningRegion: '',
    helpPathStyleAccess: '',
    validationEndpointFail: '',
    validationBucketFail: '',
    validationAccessKeyFail: '',
    validationSecretKeyFail: '',
  };

  async created(): Promise<void> {
    this.settings = newS3BucketSettings(this.initial);
    await I18n.loadToObject(this.i18n);
  }

  get hasAdvancedSettings(): boolean {
    return (this.initial.signingRegion ?? '') !== '' || !this.initial.pathStyleAccess;
  }

  id(field: string): string {
    return `${this.idPrefix}-${field}`;
  }

  isValid(field: RequiredField): boolean {
    const value = this.settings[field];
    if (field === 'protocol') {
      return value === 'http' || value === 'https';
    }
    return typeof value === 'string' && value.trim() !== '';
  }

  state(field: RequiredField): Record<string, boolean> {
    return { 'is-invalid': this.validated && !this.isValid(field) };
  }

  normalizeEndpoint(): void {
    const match = /^(https?):\/\/(.*)$/i.exec(this.settings.endpoint.trim());
    if (match) {
      const [, protocol, endpoint] = match;
      this.settings.protocol = protocol.toLowerCase();
      this.settings.endpoint = endpoint;
    }
    this.settings.endpoint = this.settings.endpoint.trim().replace(/\/+$/, '');
  }

  validate(): boolean {
    this.normalizeEndpoint();
    this.validated = true;
    return REQUIRED_FIELDS.every((field) => this.isValid(field));
  }

  getSettings(): S3BucketSettings {
    return { ...this.settings };
  }
}
</script>

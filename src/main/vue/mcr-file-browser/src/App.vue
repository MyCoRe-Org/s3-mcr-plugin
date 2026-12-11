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
  <div id="app">
    <!-- Loading bar -->
    <div class="mb-3" v-if="!loaded">
      <b-spinner label="Spinning"></b-spinner>
    </div>
    <!-- Normal viewer-->
    <div class="mb-3" v-else-if="storeDerivates.length > 0">
      <h3> {{ i18n.headline }}</h3>
      <div class="card">
        <div class="card-header">
          <div class="row">
            <div class="col">
              <select v-if="storeDerivates.length > 1" class="form-control" v-model="current">
                <option v-for="derivate in storeDerivates" :value="derivate" :key="derivate.id">
                  {{ derivate.title }}
                </option>
              </select>
              <span v-else class="title">{{ storeDerivates[0].title }}</span>
            </div>
            <div class="col-auto options" v-if="hasActions">
              <b-dropdown variant="link"
                          toggle-class="text-decoration-none">
                <template #button-content>
                  <span class="fas fa-cog"></span><span> Aktionen</span>
                </template>
                <b-dropdown-item v-if="canCreate" v-on:click="openCreate">
                  {{ i18n.addBucket }}
                </b-dropdown-item>
                <b-dropdown-item v-if="current.canManage" v-on:click="openInfo">
                  {{ i18n.displayInfo }}
                </b-dropdown-item>
                <b-dropdown-item v-if="current.canEdit"
                  :href="baseUrl + 'editor/editor-derivate.xed?derivateid=' + current.id">
                  {{ i18n.manageDerivate }}
                </b-dropdown-item>
                <b-dropdown-item v-b-modal.modal-2 v-if="current.canDelete">
                  {{ i18n.deleteBucket }}
                </b-dropdown-item>
              </b-dropdown>
            </div>
          </div>
        </div>
        <div class="card-body p-0">
          <b-alert :show="indexStatus === 'PENDING'" variant="info" class="m-2">
            {{ i18n.indexPending }}
          </b-alert>
          <b-alert :show="indexStatus === 'FAILED'" variant="danger" class="m-2">
            {{ i18n.indexFailed }}
          </b-alert>
          <file-browser-derivate :key="current.id"
                                 :base-url="baseUrl"
                                 :object-id="objectId"
                                 :derivate-id="current.id"
                                 :token="token"
                                 :title="current.title"
          />
        </div>
      </div>
    </div>
    <!-- creation dialog, without viewer -->
    <div v-else-if="canCreate">
      <h3>{{ i18n.headline }}</h3>
      <div class="jumbotron text-center">
        <a href="#" v-on:click.prevent="openCreate">{{ i18n.addBucket }}</a>
      </div>
    </div>

    <b-modal id="modal-3" :title="i18n.displayInfo" hide-footer hide-backdrop>
      <b-alert :show="infoErrorMessage !== null" variant="danger">
        {{ infoErrorMessage }}
      </b-alert>
      <dl v-for="(value, name) in settings" :key="name">
        <dt>{{ i18n[name] || name }}</dt>
        <dd>{{ value }}</dd>
      </dl>
      <dl v-if="downloadProxy">
        <dt>{{ i18n.downloadProxy }}</dt>
        <dd>{{ downloadProxy }}</dd>
      </dl>
    </b-modal>

    <b-modal id="modal-1" :title="i18n.addBucket" hide-footer hide-backdrop>
      <new-s3-file-system-form v-on:saveBucket="saveBucket" :download-proxies="downloadProxies">
        <b-alert v-model="showAddBucketError" dismissible variant="danger">
          {{ i18n.addBucketError }}
          {{ addBucketErrorMessage }}
        </b-alert>
      </new-s3-file-system-form>
    </b-modal>

    <b-modal id="modal-2" :title="i18n.deleteBucket" hide-footer hide-backdrop>
      <b-alert v-model="showDeleteBucketError" dismissible variant="danger">
        {{ i18n.deleteBucketError }}
        {{ deleteErrorMessage }}
      </b-alert>
      <p>{{ i18n.deleteBucketModal }}</p>
      <b-button v-if="current" variant="danger" v-on:click="removeBucket(current)">
        {{ i18n.deleteBucket }}
      </b-button>
    </b-modal>
  </div>
</template>

<script lang="ts">
import { Component, Prop, Vue } from 'vue-property-decorator';
import FileBrowserDerivate from '@/components/FileBrowserDerivate.vue';
import NewS3FileSystemForm from '@/components/NewS3FileSystemForm.vue';
import {
  BNavItem,
  BSpinner,
  ModalPlugin,
  AlertPlugin,
  BDropdown,
  BDropdownItem,
  BButton,
} from 'bootstrap-vue';
import I18n from '@/i18n';
import {
  DownloadProxy,
  IndexStatus,
  S3BucketSettings,
  StoreDerivate,
  StoreInfo,
  Token,
} from '@/model';
import {
  createS3Store,
  deleteDerivate,
  getDownloadProxies,
  getErrorMessage,
  getStore,
  getStoreSettings,
  loadToken,
} from '@/api/Client';

Vue.use(ModalPlugin);
Vue.use(AlertPlugin);

@Component({
  components: {
    NewS3FileSystemForm,
    FileBrowserDerivate,
    BSpinner,
    BNavItem,
    BDropdown,
    BDropdownItem,
    BButton,
  },
})
export default class FileBrowser extends Vue {
  @Prop({
    default: 'http://localhost:8291/mir/',
  })
  baseUrl!: string;

  @Prop({
    default: 'mir_mods_00000005',
  })
  objectId!: string;

  @Prop({
    default: '[{"id":"mir_derivate_00000005","title":"Bucket","canEdit":true,"canManage":true,"canDelete":true}]',
  })
  stores!: string;

  @Prop({
    type: Boolean,
    default: false,
  })
  canCreate!: boolean;

  storeDerivates: StoreDerivate[] = [];

  current: StoreDerivate | null = null;

  indexStatuses: Record<string, IndexStatus> = {};

  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  settings: Record<string, any> = {};

  downloadProxy: string | null = null;

  infoErrorMessage: string | null = null;

  showAddBucketError = false;

  showDeleteBucketError = false;

  deleteErrorMessage = '';

  addBucketErrorMessage = '';

  downloadProxies: string[] = [];

  token?: Token;

  loaded = false;

  i18n: Record<string, string> = {
    addBucketError: '',
    addBucket: '',
    deleteBucket: '',
    deleteBucketError: '',
    deleteBucketModal: '',
    headline: '',
    displayInfo: '',
    manageDerivate: '',
    indexPending: '',
    indexFailed: '',
    endpoint: '',
    bucket: '',
    accessKey: '',
    pathStyleAccess: '',
    directory: '',
    protocol: '',
    downloadProxy: '',
  };

  get indexStatus(): IndexStatus | null {
    return this.current === null ? null : this.indexStatuses[this.current.id] ?? null;
  }

  get hasActions(): boolean {
    if (this.canCreate) {
      return true;
    }
    const { current } = this;
    return current !== null && (current.canEdit || current.canManage || current.canDelete);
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
      } else if (response.status !== 404) {
        console.error('Error while loading store', derivates[i].id);
      }
    }));
    this.indexStatuses = indexStatuses;
    this.storeDerivates = derivates.filter((derivate, i) => responses[i].status !== 404);
    if (this.storeDerivates.length > 0) {
      [this.current] = this.storeDerivates;
    }
    this.loaded = true;
  }

  async openInfo(): Promise<void> {
    if (this.current === null) {
      return;
    }
    this.infoErrorMessage = null;
    this.settings = {};
    this.downloadProxy = null;
    const { id } = this.current;
    const settingsResponse = await getStoreSettings(this.baseUrl, this.objectId, id, this.token);
    const storeResponse = await getStore(this.baseUrl, this.objectId, id, this.token);
    if (settingsResponse.ok && storeResponse.ok) {
      this.settings = await settingsResponse.json();
      const store: StoreInfo = await storeResponse.json();
      this.downloadProxy = store.downloadProxy;
    } else {
      const failed = settingsResponse.ok ? storeResponse : settingsResponse;
      this.infoErrorMessage = await getErrorMessage(failed);
    }
    this.$bvModal.show('modal-3');
  }

  async openCreate(): Promise<void> {
    this.showAddBucketError = false;
    this.downloadProxies = await this.loadDownloadProxies();
    this.$bvModal.show('modal-1');
  }

  async loadDownloadProxies(): Promise<string[]> {
    const response = await getDownloadProxies(this.baseUrl, this.token);
    if (!response.ok) {
      console.error('Error while loading download proxies');
      return [];
    }
    const proxies: DownloadProxy[] = await response.json();
    return proxies.map((proxy) => proxy.id);
  }

  async removeBucket(derivate: StoreDerivate): Promise<void> {
    this.showDeleteBucketError = false;
    try {
      const resp = await deleteDerivate(this.baseUrl, this.objectId, derivate.id, this.token);
      if (resp.ok) {
        window.location.reload();
      } else {
        this.showDeleteBucketError = true;
        this.deleteErrorMessage = await getErrorMessage(resp);
      }
    } catch (e) {
      this.showDeleteBucketError = true;
      this.deleteErrorMessage = 'Error while removing bucket';
    }
  }

  async saveBucket(bucketSettings: S3BucketSettings, downloadProxy: string | null): Promise<void> {
    this.showAddBucketError = false;
    try {
      const resp = await createS3Store(
        this.baseUrl,
        this.objectId,
        bucketSettings,
        downloadProxy,
        this.token,
      );
      if (resp.ok) {
        window.location.reload();
      } else {
        this.showAddBucketError = true;
        this.addBucketErrorMessage = await getErrorMessage(resp);
      }
    } catch (e) {
      this.showAddBucketError = true;
      this.addBucketErrorMessage = 'Error while saving bucket';
    }
  }
}
</script>
<style scoped>
.options button * {
  color: #2c3e50;
  font-size: 12px;
}

.jumbotron {
  padding: 1.25rem;
  border: 1px solid rgba(0,0,0,0.125);
}

.card-header span.title {
  display: flex;
  align-items: center;
  justify-content: left;
  height: 100%;
}
</style>

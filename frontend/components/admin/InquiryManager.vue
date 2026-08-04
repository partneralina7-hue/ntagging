<script setup lang="ts">
import type { AdminInquiry, InquiryStatus } from '../../types/admin'
import { useAdminService } from '../../services/admin'

const admin = useAdminService()
const statuses: InquiryStatus[] = ['NEW', 'IN_PROGRESS', 'QUOTED', 'CLOSED', 'SPAM']
const records = ref<AdminInquiry[]>([])
const total = ref(0)
const totalPages = ref(0)
const page = ref(0)
const size = 20
const keyword = ref('')
const status = ref<InquiryStatus | ''>('')
const loading = ref(true)
const exporting = ref(false)
const savingId = ref<string | null>(null)
const errorMessage = ref('')
const successMessage = ref('')

async function load(resetPage = false) {
  if (resetPage) page.value = 0
  loading.value = true
  errorMessage.value = ''
  try {
    const result = await admin.getInquiries({ keyword: keyword.value, status: status.value, page: page.value, size })
    records.value = result.records.map(item => ({ ...item }))
    total.value = result.total
    totalPages.value = result.totalPages
  } catch (error: unknown) {
    errorMessage.value = (error as Error).message
  } finally {
    loading.value = false
  }
}

async function save(item: AdminInquiry) {
  if (savingId.value) return
  savingId.value = item.id
  errorMessage.value = ''
  try {
    const updated = await admin.updateInquiry(item.id, { status: item.status, internalNotes: item.internalNotes })
    const index = records.value.findIndex(record => record.id === updated.id)
    if (index >= 0) records.value[index] = { ...updated }
    successMessage.value = `${updated.publicNumber} saved.`
  } catch (error: unknown) {
    errorMessage.value = (error as Error).message
  } finally {
    savingId.value = null
  }
}

async function exportCsv() {
  if (exporting.value) return
  exporting.value = true
  errorMessage.value = ''
  try {
    const blob = await admin.exportInquiries({ keyword: keyword.value, status: status.value })
    // 下载只使用临时对象 URL，完成后立即释放，不把客户数据写入浏览器持久存储。
    if (blob instanceof Blob) {
      const url = URL.createObjectURL(blob)
      try {
        const link = document.createElement('a')
        link.href = url
        link.download = 'inquiries.csv'
        link.click()
      } finally {
        URL.revokeObjectURL(url)
      }
    }
  } catch (error: unknown) {
    errorMessage.value = (error as Error).message
  } finally {
    exporting.value = false
  }
}

onMounted(() => load())
</script>

<template>
  <section class="admin-panel">
    <form class="admin-filter-bar" @submit.prevent="load(true)">
      <div class="admin-field"><label for="inquiry-keyword">Keyword</label><input id="inquiry-keyword" v-model="keyword" placeholder="Reference, customer, company or email"></div>
      <div class="admin-field"><label for="inquiry-status">Status</label><select id="inquiry-status" v-model="status"><option value="">All statuses</option><option v-for="item in statuses" :key="item" :value="item">{{ item.replace('_', ' ') }}</option></select></div>
      <div class="admin-actions"><button class="admin-button" type="submit" :disabled="loading">Filter</button><button class="admin-button admin-button--secondary" type="button" data-test="export-csv" :disabled="exporting" @click="exportCsv">{{ exporting ? 'Exporting…' : 'Export CSV' }}</button></div>
    </form>
    <div v-if="errorMessage" class="admin-message admin-message--error" role="alert">{{ errorMessage }}</div>
    <div v-if="successMessage" class="admin-message admin-message--success" role="status">{{ successMessage }}</div>
    <p v-if="loading">Loading inquiries…</p>
    <template v-else>
      <p>{{ total }} inquiries</p>
      <div class="admin-table-wrap"><table class="inquiry-table"><thead><tr><th>Inquiry</th><th>Customer</th><th>Request</th><th>Status and notes</th></tr></thead><tbody><tr v-for="item in records" :key="item.id"><td><strong>{{ item.publicNumber }}</strong><br><time :datetime="item.createdAt">{{ new Date(item.createdAt).toLocaleString('en-US') }}</time></td><td><strong>{{ item.name }}</strong><br>{{ item.company }} · {{ item.country }}<br><a :href="`mailto:${item.email}`">{{ item.email }}</a><br>{{ item.phone }}</td><td><strong>{{ item.productName || 'General inquiry' }}</strong><br><span v-if="item.productSku">{{ item.productSku }}</span><br>Quantity: {{ item.quantity || 'Not provided' }}<p class="inquiry-message">{{ item.message }}</p></td><td><div class="admin-field"><label :for="`inquiry-status-${item.id}`">Status</label><select :id="`inquiry-status-${item.id}`" v-model="item.status" :data-test="`inquiry-status-${item.id}`"><option v-for="option in statuses" :key="option" :value="option">{{ option.replace('_', ' ') }}</option></select></div><div class="admin-field"><label :for="`inquiry-notes-${item.id}`">Internal notes</label><textarea :id="`inquiry-notes-${item.id}`" v-model="item.internalNotes" :data-test="`inquiry-notes-${item.id}`" rows="4" maxlength="5000" /></div><button class="admin-button admin-button--small" type="button" :data-test="`inquiry-save-${item.id}`" :disabled="savingId === item.id" @click="save(item)">Save</button></td></tr><tr v-if="!records.length"><td colspan="4">No inquiries found.</td></tr></tbody></table></div>
      <div class="admin-pagination"><button class="admin-button admin-button--secondary" type="button" :disabled="page === 0" @click="page--; load()">Previous</button><span>Page {{ page + 1 }} of {{ Math.max(totalPages, 1) }}</span><button class="admin-button admin-button--secondary" type="button" :disabled="page + 1 >= totalPages" @click="page++; load()">Next</button></div>
    </template>
  </section>
</template>

<script setup lang="ts">
import type { AdminCategory, AdminCategoryInput } from '../../types/admin'
import { useAdminService } from '../../services/admin'

const admin = useAdminService()
const categories = ref<AdminCategory[]>([])
const editingId = ref<string | null>(null)
const loading = ref(true)
const saving = ref(false)
const deletingId = ref<string | null>(null)
const errorMessage = ref('')
const successMessage = ref('')
const form = reactive<AdminCategoryInput>({ parentId: null, name: '', slug: '', sortOrder: 0, published: true })

function resetForm() {
  editingId.value = null
  Object.assign(form, { parentId: null, name: '', slug: '', sortOrder: 0, published: true })
}

function edit(category: AdminCategory) {
  editingId.value = category.id
  Object.assign(form, { parentId: category.parentId, name: category.name, slug: category.slug, sortOrder: category.sortOrder, published: category.published })
  errorMessage.value = ''
}

async function load() {
  loading.value = true
  try {
    categories.value = await admin.getCategories()
  } catch (error: unknown) {
    errorMessage.value = (error as Error).message
  } finally {
    loading.value = false
  }
}

async function save() {
  if (saving.value) return
  errorMessage.value = ''
  successMessage.value = ''
  if (!form.name.trim() || !form.slug.trim()) {
    errorMessage.value = 'Name and slug are required.'
    return
  }
  saving.value = true
  const body: AdminCategoryInput = {
    parentId: form.parentId || null,
    name: form.name.trim(),
    slug: form.slug.trim(),
    sortOrder: Number(form.sortOrder) || 0,
    published: form.published
  }
  try {
    if (editingId.value) await admin.updateCategory(editingId.value, body)
    else await admin.createCategory(body)
    successMessage.value = editingId.value ? 'Category updated.' : 'Category created.'
    resetForm()
    await load()
  } catch (error: unknown) {
    errorMessage.value = (error as Error).message
  } finally {
    saving.value = false
  }
}

async function remove(category: AdminCategory) {
  if (deletingId.value || !window.confirm(`Delete category “${category.name}”?`)) return
  deletingId.value = category.id
  errorMessage.value = ''
  try {
    await admin.deleteCategory(category.id)
    successMessage.value = 'Category deleted.'
    await load()
  } catch (error: unknown) {
    errorMessage.value = (error as Error).message
  } finally {
    deletingId.value = null
  }
}

onMounted(load)
</script>

<template>
  <div class="admin-split">
    <section class="admin-panel" aria-labelledby="category-form-heading">
      <h2 id="category-form-heading">{{ editingId ? 'Edit category' : 'Create category' }}</h2>
      <form novalidate @submit.prevent="save">
        <div v-if="errorMessage" class="admin-message admin-message--error" role="alert">{{ errorMessage }}</div>
        <div v-if="successMessage" class="admin-message admin-message--success" role="status">{{ successMessage }}</div>
        <div class="admin-field"><label for="category-name">Name *</label><input id="category-name" v-model="form.name" required maxlength="255"></div>
        <div class="admin-field"><label for="category-slug">Slug *</label><input id="category-slug" v-model="form.slug" required pattern="[a-z0-9]+(?:-[a-z0-9]+)*" maxlength="180"></div>
        <div class="admin-field"><label for="category-parent">Parent category</label><select id="category-parent" v-model="form.parentId"><option :value="null">None</option><option v-for="item in categories.filter(item => item.id !== editingId)" :key="item.id" :value="item.id">{{ item.name }}</option></select></div>
        <div class="admin-field"><label for="category-sort">Sort order</label><input id="category-sort" v-model.number="form.sortOrder" type="number"></div>
        <label class="admin-check"><input v-model="form.published" type="checkbox"> Published</label>
        <div class="admin-actions"><button class="admin-button" type="submit" :disabled="saving">{{ saving ? 'Saving…' : 'Save category' }}</button><button v-if="editingId" class="admin-button admin-button--secondary" type="button" @click="resetForm">Cancel</button></div>
      </form>
    </section>

    <section class="admin-panel" aria-labelledby="category-list-heading">
      <h2 id="category-list-heading">Categories</h2>
      <p v-if="loading">Loading categories…</p>
      <div v-else class="admin-table-wrap"><table><thead><tr><th>Name</th><th>Slug</th><th>Order</th><th>Status</th><th>Actions</th></tr></thead><tbody><tr v-for="item in categories" :key="item.id"><td>{{ item.name }}</td><td><code>{{ item.slug }}</code></td><td>{{ item.sortOrder }}</td><td>{{ item.published ? 'Published' : 'Draft' }}</td><td class="admin-row-actions"><button type="button" class="admin-link-button" :aria-label="`Edit ${item.name}`" @click="edit(item)">Edit</button><button type="button" class="admin-link-button admin-link-button--danger" :disabled="deletingId === item.id" :aria-label="`Delete ${item.name}`" @click="remove(item)">Delete</button></td></tr><tr v-if="!categories.length"><td colspan="5">No categories found.</td></tr></tbody></table></div>
    </section>
  </div>
</template>

// @vitest-environment nuxt
import { mountSuspended, mockNuxtImport } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import CategoryManager from '../components/admin/CategoryManager.vue'
import InquiryManager from '../components/admin/InquiryManager.vue'
import ProductForm from '../components/admin/ProductForm.vue'
import { resetAdminCsrfToken } from '../services/admin'

const navigateToMock = vi.hoisted(() => vi.fn())
mockNuxtImport('navigateTo', () => navigateToMock)

describe('后台真实组件会话过期', () => {
  beforeEach(() => {
    resetAdminCsrfToken()
    navigateToMock.mockReset()
    window.history.replaceState({}, '', '/admin/categories?view=all')
  })

  it('页面加载遇到 401 清内存状态并跳转带安全 redirect 的登录页', async () => {
    vi.stubGlobal('$fetch', vi.fn().mockRejectedValue({ statusCode: 401 }))
    await mountSuspended(CategoryManager)
    await flushPromises()
    expect(navigateToMock).toHaveBeenCalledWith('/admin/login?redirect=%2Fadmin%2Fcategories%3Fview%3Dall', { replace: true })
  })

  it('保存遇到 401 只触发一次集中登录跳转', async () => {
    const fetcher = vi.fn().mockImplementation((path: string, options: { method: string }) => {
      if (path === '/admin/categories' && options.method === 'GET') return Promise.resolve([])
      if (path === '/admin/auth/csrf') return Promise.resolve({ headerName: 'X-XSRF-TOKEN', token: 'save' })
      return Promise.reject({ statusCode: 401 })
    })
    vi.stubGlobal('$fetch', fetcher)
    const wrapper = await mountSuspended(CategoryManager)
    await flushPromises()
    await wrapper.get('#category-name').setValue('RFID')
    await wrapper.get('#category-slug').setValue('rfid')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(navigateToMock).toHaveBeenCalledOnce()
  })

  it('上传遇到 401 使用商品编辑页作为安全 redirect', async () => {
    window.history.replaceState({}, '', '/admin/products/new')
    const fetcher = vi.fn().mockImplementation((path: string) => {
      if (path === '/admin/categories') return Promise.resolve([{ id: '1', parentId: null, name: 'RFID', slug: 'rfid', sortOrder: 0, published: true }])
      if (path === '/admin/auth/csrf') return Promise.resolve({ headerName: 'X-XSRF-TOKEN', token: 'upload' })
      return Promise.reject({ statusCode: 401 })
    })
    vi.stubGlobal('$fetch', fetcher)
    const wrapper = await mountSuspended(ProductForm)
    await flushPromises()
    const file = new File(['image'], 'tag.webp', { type: 'image/webp' })
    Object.defineProperty(wrapper.get('#main-image-upload').element, 'files', { value: [file] })
    await wrapper.get('#main-image-upload').trigger('change')
    await flushPromises()
    expect(navigateToMock).toHaveBeenCalledWith('/admin/login?redirect=%2Fadmin%2Fproducts%2Fnew', { replace: true })
  })

  it('CSV 遇到 401 跳转登录且不尝试创建下载 URL', async () => {
    window.history.replaceState({}, '', '/admin/inquiries?status=NEW')
    const createObjectURL = vi.fn()
    Object.defineProperty(URL, 'createObjectURL', { configurable: true, value: createObjectURL })
    const fetcher = vi.fn().mockImplementation((path: string) => path.endsWith('export.csv')
      ? Promise.reject({ statusCode: 401 })
      : Promise.resolve({ records: [], total: 0, page: 0, size: 20, totalPages: 0 }))
    vi.stubGlobal('$fetch', fetcher)
    const wrapper = await mountSuspended(InquiryManager)
    await flushPromises()
    await wrapper.get('[data-test="export-csv"]').trigger('click')
    await flushPromises()
    expect(navigateToMock).toHaveBeenCalledWith('/admin/login?redirect=%2Fadmin%2Finquiries%3Fstatus%3DNEW', { replace: true })
    expect(createObjectURL).not.toHaveBeenCalled()
  })
})

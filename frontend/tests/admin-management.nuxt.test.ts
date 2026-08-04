// @vitest-environment nuxt
import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import CategoryManager from '../components/admin/CategoryManager.vue'
import InquiryManager from '../components/admin/InquiryManager.vue'
import ProductForm from '../components/admin/ProductForm.vue'
import ProductManager from '../components/admin/ProductManager.vue'

const api = vi.hoisted(() => ({
  getCategories: vi.fn(), createCategory: vi.fn(), updateCategory: vi.fn(), deleteCategory: vi.fn(),
  getProduct: vi.fn(), createProduct: vi.fn(), updateProduct: vi.fn(), upload: vi.fn(),
  getProducts: vi.fn(), deleteProduct: vi.fn(),
  getInquiries: vi.fn(), updateInquiry: vi.fn(), exportInquiries: vi.fn()
}))

vi.mock('../services/admin', async (importOriginal) => {
  const original = await importOriginal<typeof import('../services/admin')>()
  return { ...original, useAdminService: () => api }
})

const category = { id: '9007199254740993', parentId: null, name: 'RFID Products', slug: 'rfid-products', sortOrder: 1, published: true }
const product = {
  id: '9007199254740999', categoryId: category.id, categoryName: category.name, sku: 'RF-100', name: 'RFID Tag', slug: 'rfid-tag',
  summary: '', description: '', mainImageUrl: '/uploads/products/main.webp', galleryImages: ['/uploads/products/a.webp', '/uploads/products/b.webp'],
  features: ['Durable'], specifications: { Frequency: '13.56 MHz' }, applications: ['Events'], documentUrl: '/uploads/documents/spec.pdf',
  featured: true, sortOrder: 2, published: true, seoTitle: '', seoDescription: '', createdAt: '2026-08-04T00:00:00Z', updatedAt: '2026-08-04T00:00:00Z'
}

describe('后台管理真实组件', () => {
  beforeEach(() => {
    Object.values(api).forEach(mock => mock.mockReset())
    api.getCategories.mockResolvedValue([category])
  })

  it('分类创建成功后重载服务端列表，Slug 冲突保留表单并展示服务端错误', async () => {
    api.createCategory.mockResolvedValue(category)
    const wrapper = await mountSuspended(CategoryManager)
    await flushPromises()
    await wrapper.get('#category-name').setValue('Wristbands')
    await wrapper.get('#category-slug').setValue('wristbands')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(api.createCategory).toHaveBeenCalledWith(expect.objectContaining({ name: 'Wristbands', slug: 'wristbands' }))
    expect(api.getCategories).toHaveBeenCalledTimes(2)

    api.createCategory.mockRejectedValue({ statusCode: 409, message: 'Category slug already exists.' })
    await wrapper.get('#category-name').setValue('Duplicate')
    await wrapper.get('#category-slug').setValue('rfid-products')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('Category slug already exists.')
  })

  it('商品表单校验必填，并转换逐行字段、规格、上传及图集顺序，保存后重读', async () => {
    api.getProduct.mockResolvedValue(product)
    api.updateProduct.mockResolvedValue(product)
    api.upload.mockResolvedValueOnce({ url: '/uploads/products/new.webp' })
    const wrapper = await mountSuspended(ProductForm, { props: { productId: product.id } })
    await flushPromises()

    await wrapper.get('#product-name').setValue('')
    await wrapper.get('form').trigger('submit')
    expect(wrapper.get('[role="alert"]').text()).toContain('Name is required')

    await wrapper.get('#product-name').setValue('RFID Tag Updated')
    await wrapper.get('#product-features').setValue('Durable\n\nWater resistant')
    await wrapper.get('#product-applications').setValue('Events\nAccess control')
    await wrapper.get('[data-test="spec-key-0"]').setValue('Frequency')
    await wrapper.get('[data-test="spec-value-0"]').setValue('860–960 MHz')
    await wrapper.get('[data-test="gallery-down-0"]').trigger('click')
    const file = new File(['image'], 'new.webp', { type: 'image/webp' })
    Object.defineProperty(wrapper.get('#gallery-upload').element, 'files', { value: [file] })
    await wrapper.get('#gallery-upload').trigger('change')
    await flushPromises()
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(api.upload).toHaveBeenCalledWith(file, 'PRODUCT_IMAGE')
    expect(api.updateProduct).toHaveBeenCalledWith(product.id, expect.objectContaining({
      name: 'RFID Tag Updated', features: ['Durable', 'Water resistant'], applications: ['Events', 'Access control'],
      specifications: { Frequency: '860–960 MHz' }, galleryImages: ['/uploads/products/b.webp', '/uploads/products/a.webp', '/uploads/products/new.webp'],
      featured: true, published: true
    }))
    expect(api.getProduct).toHaveBeenCalledTimes(2)
  })

  it('商品主图和 PDF 使用各自上传用途，列表组合筛选且确认后删除并重载', async () => {
    api.getProduct.mockResolvedValue(product)
    api.upload
      .mockResolvedValueOnce({ url: '/uploads/products/replacement.webp' })
      .mockResolvedValueOnce({ url: '/uploads/documents/replacement.pdf' })
    const formWrapper = await mountSuspended(ProductForm, { props: { productId: product.id } })
    await flushPromises()
    const mainFile = new File(['image'], 'replacement.webp', { type: 'image/webp' })
    const pdfFile = new File(['pdf'], 'replacement.pdf', { type: 'application/pdf' })
    Object.defineProperty(formWrapper.get('#main-image-upload').element, 'files', { value: [mainFile] })
    await formWrapper.get('#main-image-upload').trigger('change')
    Object.defineProperty(formWrapper.get('#document-upload').element, 'files', { value: [pdfFile] })
    await formWrapper.get('#document-upload').trigger('change')
    await flushPromises()
    expect(api.upload).toHaveBeenNthCalledWith(1, mainFile, 'PRODUCT_IMAGE')
    expect(api.upload).toHaveBeenNthCalledWith(2, pdfFile, 'PRODUCT_DOCUMENT')

    api.getProducts.mockResolvedValue({ records: [product], total: 1, page: 0, size: 20, totalPages: 1 })
    api.deleteProduct.mockResolvedValue(undefined)
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const listWrapper = await mountSuspended(ProductManager)
    await flushPromises()
    await listWrapper.get('#products-keyword').setValue('tag + sensor?')
    await listWrapper.get('#products-category').setValue(category.id)
    await listWrapper.get('#products-published').setValue('false')
    await listWrapper.get('form').trigger('submit')
    await flushPromises()
    expect(api.getProducts).toHaveBeenLastCalledWith(expect.objectContaining({ keyword: 'tag + sensor?', categoryId: category.id, published: false }))
    await listWrapper.get(`[aria-label="Delete ${product.name}"]`).trigger('click')
    await flushPromises()
    expect(api.deleteProduct).toHaveBeenCalledWith(product.id)
    expect(api.getProducts).toHaveBeenCalledTimes(3)
  })

  it('询盘状态和备注由服务端响应更新，并用当前筛选导出 CSV', async () => {
    const inquiry = { id: '20', publicNumber: 'INQ-ABC', productId: product.id, productSku: product.sku, productName: product.name, name: 'Taylor', company: 'Buyer Co', country: 'US', email: 'buyer@example.com', phone: '', quantity: '5000', message: 'Quote please', status: 'NEW', internalNotes: '', createdAt: '2026-08-04T00:00:00Z', updatedAt: '2026-08-04T00:00:00Z' }
    api.getInquiries.mockResolvedValue({ records: [inquiry], total: 1, page: 0, size: 20, totalPages: 1 })
    api.updateInquiry.mockResolvedValue({ ...inquiry, status: 'QUOTED', internalNotes: 'Sent quote' })
    const wrapper = await mountSuspended(InquiryManager)
    await flushPromises()
    await wrapper.get('[data-test="inquiry-status-20"]').setValue('QUOTED')
    await wrapper.get('[data-test="inquiry-notes-20"]').setValue('Sent quote')
    await wrapper.get('[data-test="inquiry-save-20"]').trigger('click')
    await flushPromises()
    expect(api.updateInquiry).toHaveBeenCalledWith('20', { status: 'QUOTED', internalNotes: 'Sent quote' })
    expect(wrapper.get('[role="status"]').text()).toContain('INQ-ABC')

    await wrapper.get('#inquiry-keyword').setValue('Buyer & Co')
    await wrapper.get('#inquiry-status').setValue('QUOTED')
    await wrapper.get('[data-test="export-csv"]').trigger('click')
    expect(api.exportInquiries).toHaveBeenCalledWith({ status: 'QUOTED', keyword: 'Buyer & Co' })
  })
})

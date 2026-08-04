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
    api.upload
      .mockResolvedValueOnce({ url: '/uploads/products/new.webp' })
      .mockResolvedValueOnce({ url: '/uploads/products/new-main.webp' })
      .mockResolvedValueOnce({ url: '/uploads/documents/new-spec.pdf' })
    const wrapper = await mountSuspended(ProductForm, { props: { productId: product.id } })
    await flushPromises()

    await wrapper.get('#product-category').setValue('')
    await wrapper.get('#product-sku').setValue('')
    await wrapper.get('#product-name').setValue('')
    await wrapper.get('#product-slug').setValue('')
    await wrapper.get('form').trigger('submit')
    expect(wrapper.get('[role="alert"]').text()).toContain('Category is required')
    for (const field of ['category', 'sku', 'name', 'slug']) {
      const control = wrapper.get(`#product-${field}`)
      expect(control.attributes('aria-invalid')).toBe('true')
      expect(control.attributes('aria-describedby')).toBe(`product-${field}-error`)
      expect(wrapper.get(`#product-${field}-error`).text()).toContain('required')
    }

    await wrapper.get('#product-category').setValue(category.id)
    await wrapper.get('#product-sku').setValue('RF-200')
    await wrapper.get('#product-name').setValue('RFID Tag Updated')
    await wrapper.get('#product-slug').setValue('rfid-tag-updated')
    await wrapper.get('#product-summary').setValue('Updated summary')
    await wrapper.get('#product-description').setValue('Updated description')
    await wrapper.get('#product-sort').setValue('18')
    await wrapper.get('#product-features').setValue('Durable\n\nWater resistant')
    await wrapper.get('#product-applications').setValue('Events\nAccess control')
    await wrapper.get('[data-test="spec-key-0"]').setValue('Frequency')
    await wrapper.get('[data-test="spec-value-0"]').setValue('860–960 MHz')
    await wrapper.get('#product-seo-title').setValue('Updated RFID Tag')
    await wrapper.get('#product-seo-description').setValue('Updated SEO description')
    await wrapper.get('input[type="checkbox"]').setValue(false)
    await wrapper.findAll('input[type="checkbox"]')[1]!.setValue(false)
    await wrapper.get('[data-test="gallery-down-0"]').trigger('click')
    const galleryFile = new File(['image'], 'new.webp', { type: 'image/webp' })
    const mainFile = new File(['main'], 'main.webp', { type: 'image/webp' })
    const pdfFile = new File(['pdf'], 'spec.pdf', { type: 'application/pdf' })
    Object.defineProperty(wrapper.get('#gallery-upload').element, 'files', { value: [galleryFile] })
    await wrapper.get('#gallery-upload').trigger('change')
    Object.defineProperty(wrapper.get('#main-image-upload').element, 'files', { value: [mainFile] })
    await wrapper.get('#main-image-upload').trigger('change')
    Object.defineProperty(wrapper.get('#document-upload').element, 'files', { value: [pdfFile] })
    await wrapper.get('#document-upload').trigger('change')
    await flushPromises()
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(api.updateProduct).toHaveBeenCalledWith(product.id, {
      categoryId: category.id, sku: 'RF-200', name: 'RFID Tag Updated', slug: 'rfid-tag-updated',
      summary: 'Updated summary', description: 'Updated description', mainImageUrl: '/uploads/products/new-main.webp',
      specifications: { Frequency: '860–960 MHz' }, galleryImages: ['/uploads/products/b.webp', '/uploads/products/a.webp', '/uploads/products/new.webp'],
      features: ['Durable', 'Water resistant'], applications: ['Events', 'Access control'], documentUrl: '/uploads/documents/new-spec.pdf',
      featured: false, sortOrder: 18, published: false, seoTitle: 'Updated RFID Tag', seoDescription: 'Updated SEO description'
    })
    expect(api.getProduct).toHaveBeenCalledTimes(2)
  })

  it('前端 maxlength 与后端分类和商品明确长度保持一致', async () => {
    const categoryWrapper = await mountSuspended(CategoryManager)
    await flushPromises()
    expect(categoryWrapper.get('#category-name').attributes('maxlength')).toBe('200')
    expect(categoryWrapper.get('#category-slug').attributes('maxlength')).toBe('200')

    api.getProduct.mockResolvedValue(product)
    const productWrapper = await mountSuspended(ProductForm, { props: { productId: product.id } })
    await flushPromises()
    expect(productWrapper.get('#product-sku').attributes('maxlength')).toBe('100')
    expect(productWrapper.get('#product-name').attributes('maxlength')).toBe('255')
    expect(productWrapper.get('#product-slug').attributes('maxlength')).toBe('200')
    expect(productWrapper.get('#product-seo-title').attributes('maxlength')).toBe('255')
    expect(productWrapper.get('#product-seo-description').attributes('maxlength')).toBe('1000')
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
    const csv = new Blob(['publicNumber,status'], { type: 'text/csv' })
    api.exportInquiries.mockResolvedValue(csv)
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
    const createObjectURL = vi.fn().mockReturnValue('blob:inquiries')
    const revokeObjectURL = vi.fn()
    Object.defineProperty(URL, 'createObjectURL', { configurable: true, value: createObjectURL })
    Object.defineProperty(URL, 'revokeObjectURL', { configurable: true, value: revokeObjectURL })
    const originalCreateElement = document.createElement.bind(document)
    const anchor = originalCreateElement('a')
    const click = vi.spyOn(anchor, 'click').mockImplementation(() => { throw new Error('simulated click failure') })
    vi.spyOn(document, 'createElement').mockImplementation((tagName, options) => tagName === 'a' ? anchor : originalCreateElement(tagName, options))
    await wrapper.get('[data-test="export-csv"]').trigger('click')
    await flushPromises()
    expect(api.exportInquiries).toHaveBeenCalledWith({ status: 'QUOTED', keyword: 'Buyer & Co' })
    expect(createObjectURL).toHaveBeenCalledWith(csv)
    expect(anchor.download).toBe('inquiries.csv')
    expect(anchor.href).toBe('blob:inquiries')
    expect(click).toHaveBeenCalledOnce()
    expect(revokeObjectURL).toHaveBeenCalledWith('blob:inquiries')
  })
})

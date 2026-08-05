// @vitest-environment nuxt
import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import ProductCard from '../components/catalog/ProductCard.vue'
import ProductFilters from '../components/catalog/ProductFilters.vue'
import ProductGallery from '../components/catalog/ProductGallery.vue'
import InquiryForm from '../components/inquiry/InquiryForm.vue'
import SiteHeader from '../components/site/SiteHeader.vue'

const submitInquiry = vi.fn()

vi.mock('../services/catalog', async (importOriginal) => {
  const original = await importOriginal<typeof import('../services/catalog')>()
  return {
    ...original,
    useCatalogService: () => ({ submitInquiry })
  }
})

describe('公共官网组件', () => {
  beforeEach(() => {
    submitInquiry.mockReset()
  })

  it('移动导航通过按钮暴露并更新 aria-expanded', async () => {
    const wrapper = await mountSuspended(SiteHeader)
    const toggle = wrapper.get('button[aria-controls="primary-navigation"]')

    expect(toggle.attributes('aria-expanded')).toBe('false')
    await toggle.trigger('click')
    expect(toggle.attributes('aria-expanded')).toBe('true')
    expect(wrapper.get('#primary-navigation').text()).toContain('Products')
    expect(wrapper.get('a.button[href="/contact"]').text()).toContain('Get a Quote')
  })

  it('商品卡片展示真实目录字段、含义明确的图片替代文本且不展示价格', async () => {
    const wrapper = await mountSuspended(ProductCard, {
      props: {
        product: {
          id: '9007199254740993',
          categoryId: '4',
          categoryName: 'RFID Products',
          categorySlug: 'rfid-products',
          sku: 'RF-101',
          name: 'RFID Project Tag',
          slug: 'rfid-project-tag',
          summary: 'Configurable identification for project discussions.',
          mainImageUrl: '/uploads/rfid.webp',
          applications: ['Access Control'],
          featured: true
        }
      }
    })

    expect(wrapper.get('img').attributes('alt')).toBe('RFID Project Tag')
    expect(wrapper.text()).toContain('RF-101')
    expect(wrapper.get('a').attributes('href')).toBe('/products/rfid-project-tag')
    expect(wrapper.text()).not.toMatch(/\$|price|cart/i)
  })

  it('筛选表单发送组合条件并可清空', async () => {
    const wrapper = await mountSuspended(ProductFilters, {
      props: {
        categories: [{ id: '1', parentId: null, name: 'RFID Products', slug: 'rfid-products', sortOrder: 1 }],
        initial: { category: '', keyword: '', application: '' }
      }
    })

    await wrapper.get('#product-keyword').setValue('tag + sensor?')
    await wrapper.get('#product-category').setValue('rfid-products')
    await wrapper.get('#product-application').setValue('Access & Events')
    await wrapper.get('form').trigger('submit')
    expect(wrapper.emitted('apply')?.[0]).toEqual([{
      keyword: 'tag + sensor?',
      category: 'rfid-products',
      application: 'Access & Events'
    }])

    await wrapper.get('form').trigger('reset')
    expect(wrapper.emitted('apply')?.[1]).toEqual([{ keyword: '', category: '', application: '' }])
  })

  it('商品图库可切换缩略图、打开大图并通过键盘浏览和关闭', async () => {
    const wrapper = await mountSuspended(ProductGallery, {
      props: {
        mainImageUrl: '/uploads/main.webp',
        galleryImages: ['/uploads/side.webp', '/uploads/back.webp'],
        productName: 'RFID Project Tag'
      },
      attachTo: document.body
    })

    expect(wrapper.get('[data-testid="gallery-main-image"] img').attributes('src')).toBe('/uploads/main.webp')
    await wrapper.get('[data-testid="gallery-thumbnail-1"]').trigger('click')
    expect(wrapper.get('[data-testid="gallery-main-image"] img').attributes('src')).toBe('/uploads/side.webp')

    await wrapper.get('[data-testid="gallery-zoom"]').trigger('click')
    expect(wrapper.get('[role="dialog"]').attributes('aria-label')).toContain('RFID Project Tag')
    expect(wrapper.get('[data-testid="gallery-lightbox-image"]').attributes('src')).toBe('/uploads/side.webp')
    const closeButton = wrapper.get('[aria-label="Close enlarged image"]')
    const nextButton = wrapper.get('[aria-label="Next product image"]')
    expect(document.activeElement).toBe(closeButton.element)

    closeButton.element.focus()
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Tab', shiftKey: true }))
    expect(document.activeElement).toBe(nextButton.element)
    nextButton.element.focus()
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Tab' }))
    expect(document.activeElement).toBe(closeButton.element)

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight' }))
    await flushPromises()
    expect(wrapper.get('[data-testid="gallery-lightbox-image"]').attributes('src')).toBe('/uploads/back.webp')

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }))
    await flushPromises()
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
    expect(document.activeElement).toBe(wrapper.get('[data-testid="gallery-zoom"]').element)
  })

  it('商品变化时关闭大图并重置到新商品主图', async () => {
    const wrapper = await mountSuspended(ProductGallery, {
      props: {
        mainImageUrl: '/uploads/first-main.webp',
        galleryImages: ['/uploads/first-side.webp', '/uploads/first-back.webp'],
        productName: 'First Product'
      },
      attachTo: document.body
    })
    await wrapper.get('[data-testid="gallery-thumbnail-2"]').trigger('click')
    await wrapper.get('[data-testid="gallery-zoom"]').trigger('click')

    await wrapper.setProps({
      mainImageUrl: '/uploads/second-main.webp',
      galleryImages: ['/uploads/second-side.webp', '/uploads/second-back.webp'],
      productName: 'Second Product'
    })
    await flushPromises()

    expect(wrapper.get('[data-testid="gallery-main-image"] img').attributes('src')).toBe('/uploads/second-main.webp')
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
    expect(document.body.style.overflow).not.toBe('hidden')
  })

  it('询盘表单关联标签、阻止无效邮箱并显示错误摘要', async () => {
    const wrapper = await mountSuspended(InquiryForm)

    expect(wrapper.get('label[for="inquiry-email"]').text()).toContain('Business Email')
    await wrapper.get('#inquiry-name').setValue('Taylor')
    await wrapper.get('#inquiry-company').setValue('Example Buyer')
    await wrapper.get('#inquiry-country').setValue('United States')
    await wrapper.get('#inquiry-email').setValue('not-an-email')
    await wrapper.get('#inquiry-message').setValue('Please quote this project.')
    await wrapper.get('form').trigger('submit')

    expect(wrapper.get('[role="alert"]').text()).toContain('valid business email')
    expect(submitInquiry).not.toHaveBeenCalled()
  })

  it('提交完整询盘请求后显示公开参考编号并清空普通输入', async () => {
    submitInquiry.mockResolvedValue({
      publicNumber: 'INQ-ABC123',
      message: 'Thank you. We will contact you shortly.'
    })
    const wrapper = await mountSuspended(InquiryForm, {
      props: { productId: '9007199254740993', productName: 'RFID Project Tag' }
    })

    await wrapper.get('#inquiry-name').setValue('Taylor')
    await wrapper.get('#inquiry-company').setValue('Example Buyer')
    await wrapper.get('#inquiry-country').setValue('United States')
    await wrapper.get('#inquiry-email').setValue('buyer@example.com')
    await wrapper.get('#inquiry-phone').setValue('+1 555 0100')
    await wrapper.get('#inquiry-quantity').setValue('10,000')
    await wrapper.get('#inquiry-message').setValue('Please quote this project.')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(submitInquiry).toHaveBeenCalledWith({
      productId: '9007199254740993',
      name: 'Taylor',
      company: 'Example Buyer',
      country: 'United States',
      email: 'buyer@example.com',
      phone: '+1 555 0100',
      quantity: '10,000',
      message: 'Please quote this project.',
      website: ''
    })
    expect(wrapper.get('[role="status"]').text()).toContain('INQ-ABC123')
    expect((wrapper.get('#inquiry-name').element as HTMLInputElement).value).toBe('')
    expect(wrapper.text()).toContain('RFID Project Tag')
  })

  it('对 429 响应显示稍后重试且提交期间禁用重复提交', async () => {
    let reject!: (reason: unknown) => void
    submitInquiry.mockImplementation(() => new Promise((_resolve, rejectPromise) => { reject = rejectPromise }))
    const wrapper = await mountSuspended(InquiryForm)
    await wrapper.get('#inquiry-name').setValue('Taylor')
    await wrapper.get('#inquiry-company').setValue('Example Buyer')
    await wrapper.get('#inquiry-country').setValue('United States')
    await wrapper.get('#inquiry-email').setValue('buyer@example.com')
    await wrapper.get('#inquiry-message').setValue('Please quote this project.')

    await wrapper.get('form').trigger('submit')
    expect(wrapper.get('button[type="submit"]').attributes()).toHaveProperty('disabled')
    reject({ statusCode: 429 })
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('Please try again later')
  })
})

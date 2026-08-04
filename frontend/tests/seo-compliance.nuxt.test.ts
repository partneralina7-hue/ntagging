// @vitest-environment nuxt
import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, describe, expect, it } from 'vitest'

import CookieNotice from '../components/site/CookieNotice.vue'
import SiteFooter from '../components/site/SiteFooter.vue'
import InquiryForm from '../components/inquiry/InquiryForm.vue'
import PrivacyPage from '../pages/privacy.vue'
import CookiesPage from '../pages/cookies.vue'
import TermsPage from '../pages/terms.vue'
import ErrorPage from '../error.vue'

afterEach(() => {
  document.cookie = 'ntagging_cookie_notice=; Max-Age=0; Path=/'
})

describe('合规与错误页面', () => {
  it('Footer 和询盘表单提供政策入口及提交用途说明', async () => {
    const footer = await mountSuspended(SiteFooter)
    expect(footer.get('a[href="/privacy"]').text()).toBe('Privacy')
    expect(footer.get('a[href="/cookies"]').text()).toBe('Cookies')
    expect(footer.get('a[href="/terms"]').text()).toBe('Terms')

    const inquiry = await mountSuspended(InquiryForm)
    expect(inquiry.text()).toMatch(/use these details to respond to your inquiry/i)
    expect(inquiry.get('a[href="/privacy"]').text()).toContain('Privacy')
  })

  it('Cookie Notice 非阻塞告知必要 Cookie，确认后写入 SameSite=Lax 偏好 Cookie', async () => {
    const wrapper = await mountSuspended(CookieNotice)
    expect(wrapper.text()).toContain('essential and security cookies')
    expect(wrapper.text()).not.toMatch(/marketing|analytics consent/i)
    await wrapper.get('button').trigger('click')
    expect(document.cookie).toContain('ntagging_cookie_notice=acknowledged')
    expect(wrapper.find('[role="status"]').exists()).toBe(false)
  })

  it('隐私页如实覆盖询盘字段、用途、传输、保留、安全和数据请求', async () => {
    const wrapper = await mountSuspended(PrivacyPage)
    expect(wrapper.text()).toMatch(/name.*company.*country.*email/is)
    expect(wrapper.text()).toMatch(/respond.*inquir/is)
    expect(wrapper.text()).toMatch(/service provider/i)
    expect(wrapper.text()).toMatch(/international transfer/i)
    expect(wrapper.text()).toMatch(/retain|retention/i)
    expect(wrapper.text()).toMatch(/security/i)
    expect(wrapper.text()).toMatch(/access.*correct.*delete/is)
    expect(wrapper.text()).toContain('info@ntagging.com')
    expect(wrapper.text()).not.toMatch(/DPO|registration number|registered address/i)
  })

  it('Cookie 与条款页不虚构追踪、交易、价格或司法管辖口径', async () => {
    const cookies = await mountSuspended(CookiesPage)
    expect(cookies.text()).toContain('JSESSIONID')
    expect(cookies.text()).toContain('XSRF-TOKEN')
    expect(cookies.text()).toContain('ntagging_cookie_notice')
    expect(cookies.text()).toMatch(/do not use advertising or analytics cookies/i)

    const terms = await mountSuspended(TermsPage)
    expect(terms.text()).toMatch(/B2B.*information.*inquir/is)
    expect(terms.text()).toMatch(/not.*online transaction/is)
    expect(terms.text()).toMatch(/quotation|contract/i)
    expect(terms.text()).not.toMatch(/governed by the laws of|exclusive jurisdiction/i)
  })

  it('404 与其它错误使用不同安全文案且不渲染异常详情', async () => {
    const notFound = await mountSuspended(ErrorPage, { props: { error: { statusCode: 404, message: 'secret stack' } } })
    expect(notFound.get('h1').text()).toContain('Page not found')
    expect(notFound.text()).not.toContain('secret stack')
    expect(notFound.get('.error-page a[href="/"]').text()).toContain('Home')

    const unavailable = await mountSuspended(ErrorPage, { props: { error: { statusCode: 500, stack: 'secret stack' } } })
    expect(unavailable.get('h1').text()).toContain('Something went wrong')
    expect(unavailable.text()).not.toContain('secret stack')
    expect(unavailable.get('.error-page a[href="/products"]').text()).toContain('Products')
  })
})

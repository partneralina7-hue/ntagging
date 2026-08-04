// @vitest-environment nuxt
import { mountSuspended, mockNuxtImport } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import AdminLoginForm from '../components/admin/AdminLoginForm.vue'

const login = vi.fn()
const navigateToMock = vi.hoisted(() => vi.fn())

mockNuxtImport('navigateTo', () => navigateToMock)
vi.mock('../services/admin', async (importOriginal) => {
  const original = await importOriginal<typeof import('../services/admin')>()
  return { ...original, useAdminService: () => ({ login }) }
})

describe('后台登录', () => {
  beforeEach(() => {
    login.mockReset()
    navigateToMock.mockReset()
  })

  it('429 显示稍后重试，401 使用统一凭据错误且不泄漏密码', async () => {
    login.mockRejectedValueOnce({ statusCode: 401 }).mockRejectedValueOnce({ statusCode: 429 })
    const wrapper = await mountSuspended(AdminLoginForm, { props: { redirect: '/admin/products' } })
    await wrapper.get('#admin-username').setValue('admin')
    await wrapper.get('#admin-password').setValue('secret-value')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toBe('Invalid username or password.')
    expect(wrapper.text()).not.toContain('secret-value')

    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('Please try again later')
  })

  it('登录成功跳到经过校验的站内 redirect', async () => {
    login.mockResolvedValue({ username: 'admin' })
    const wrapper = await mountSuspended(AdminLoginForm, { props: { redirect: '//evil.example' } })
    await wrapper.get('#admin-username').setValue('admin')
    await wrapper.get('#admin-password').setValue('secret-value')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(navigateToMock).toHaveBeenCalledWith('/admin', { replace: true })
  })
})

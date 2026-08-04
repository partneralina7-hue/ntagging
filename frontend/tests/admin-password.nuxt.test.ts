// @vitest-environment nuxt
import { mountSuspended, mockNuxtImport } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import AdminPasswordForm from '../components/admin/AdminPasswordForm.vue'
import AdminLoginPage from '../pages/admin/login.vue'

const api = vi.hoisted(() => ({ changePassword: vi.fn() }))
const navigateToMock = vi.hoisted(() => vi.fn())
const routeState = vi.hoisted(() => ({ query: {} as Record<string, string> }))

mockNuxtImport('navigateTo', () => navigateToMock)
mockNuxtImport('useRoute', () => () => routeState)
vi.mock('../services/admin', async (importOriginal) => {
  const original = await importOriginal<typeof import('../services/admin')>()
  return { ...original, useAdminService: () => api }
})

describe('后台修改密码', () => {
  beforeEach(() => {
    api.changePassword.mockReset()
    navigateToMock.mockReset()
    routeState.query = {}
  })

  it('把弱密码和确认不一致关联到字段，且不发请求', async () => {
    const wrapper = await mountSuspended(AdminPasswordForm)
    await wrapper.get('#current-password').setValue('Current-Secret-42!')
    await wrapper.get('#new-password').setValue('weak')
    await wrapper.get('#confirm-password').setValue('different')
    await wrapper.get('form').trigger('submit')

    expect(wrapper.get('#new-password-error').text()).toContain('12 to 72')
    expect(wrapper.get('#confirm-password-error').text()).toContain('match')
    expect(wrapper.get('#new-password').attributes('aria-invalid')).toBe('true')
    expect(api.changePassword).not.toHaveBeenCalled()
  })

  it('阻止重复提交并发送精确 Header 对应的业务 body，成功后替换到登录页', async () => {
    let resolve!: () => void
    api.changePassword.mockImplementation(() => new Promise<void>((done) => { resolve = done }))
    const wrapper = await mountSuspended(AdminPasswordForm)
    await wrapper.get('#current-password').setValue('Current-Secret-42!')
    await wrapper.get('#new-password').setValue('New-Secret-57!')
    await wrapper.get('#confirm-password').setValue('New-Secret-57!')
    await wrapper.get('form').trigger('submit')
    await wrapper.get('form').trigger('submit')

    expect(api.changePassword).toHaveBeenCalledOnce()
    expect(api.changePassword).toHaveBeenCalledWith({ currentPassword: 'Current-Secret-42!', newPassword: 'New-Secret-57!' })
    expect(wrapper.get('button[type="submit"]').attributes()).toHaveProperty('disabled')
    resolve()
    await flushPromises()
    expect(navigateToMock).toHaveBeenCalledWith('/admin/login?passwordChanged=1', { replace: true })
    expect(wrapper.text()).not.toContain('Current-Secret-42!')
    expect(wrapper.text()).not.toContain('New-Secret-57!')
  })

  it('仅接受 12 到 72 位可打印 ASCII，并在边界校验前不发送请求', async () => {
    const wrapper = await mountSuspended(AdminPasswordForm)
    await wrapper.get('#current-password').setValue('Current-Secret-42!')

    for (const invalidPassword of [
      'Valid-Secret-42!é',
      'Valid Secret-42!',
      `Aa1!${'x'.repeat(69)}`
    ]) {
      await wrapper.get('#new-password').setValue(invalidPassword)
      await wrapper.get('#confirm-password').setValue(invalidPassword)
      await wrapper.get('form').trigger('submit')
      expect(wrapper.get('#new-password-error').text()).toContain('printable ASCII')
    }
    expect(api.changePassword).not.toHaveBeenCalled()

    const exact72Characters = `Aa1!${'x'.repeat(68)}`
    api.changePassword.mockResolvedValue(undefined)
    await wrapper.get('#new-password').setValue(exact72Characters)
    await wrapper.get('#confirm-password').setValue(exact72Characters)
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(api.changePassword).toHaveBeenCalledWith({
      currentPassword: 'Current-Secret-42!',
      newPassword: exact72Characters
    })
  })

  it('当前密码错误显示安全错误，不清空新密码或导航', async () => {
    api.changePassword.mockRejectedValue({ statusCode: 400, message: 'Current password is incorrect.' })
    const wrapper = await mountSuspended(AdminPasswordForm)
    await wrapper.get('#current-password').setValue('Wrong-Secret-42!')
    await wrapper.get('#new-password').setValue('New-Secret-57!')
    await wrapper.get('#confirm-password').setValue('New-Secret-57!')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toBe('Current password is incorrect.')
    expect(navigateToMock).not.toHaveBeenCalled()
  })

  it('登录页展示改密成功状态', async () => {
    routeState.query = { passwordChanged: '1' }
    const wrapper = await mountSuspended(AdminLoginPage)
    expect(wrapper.get('[role="status"]').text()).toContain('password has been changed')
  })
})

import { beforeEach, describe, expect, it, vi } from 'vitest'
import { withQuery } from 'ufo'

import {
  AdminApiError,
  createAdminService,
  resetAdminCsrfToken,
  safeAdminRedirect
} from '../services/admin'

describe('后台管理服务', () => {
  beforeEach(() => resetAdminCsrfToken())

  it('登录前取得 CSRF，并以凭据 Cookie 完成登录和会话重读', async () => {
    const fetcher = vi.fn()
      .mockResolvedValueOnce({ headerName: 'X-XSRF-TOKEN', token: 'csrf-1' })
      .mockResolvedValueOnce({ username: 'admin' })
      .mockResolvedValueOnce({ username: 'admin' })
    const admin = createAdminService(fetcher, '/api')

    await expect(admin.login({ username: 'admin', password: 'not-persisted' })).resolves.toEqual({ username: 'admin' })

    expect(fetcher.mock.calls[0]).toEqual(['/admin/auth/csrf', expect.objectContaining({ method: 'GET', credentials: 'include' })])
    expect(fetcher.mock.calls[1]).toEqual(['/admin/auth/login', expect.objectContaining({
      method: 'POST', credentials: 'include', headers: { 'X-XSRF-TOKEN': 'csrf-1' },
      body: { username: 'admin', password: 'not-persisted' }
    })])
    expect(fetcher.mock.calls[2]).toEqual(['/admin/auth/session', expect.objectContaining({ method: 'GET', credentials: 'include' })])
  })

  it('所有写请求复用内存 CSRF，查询可被 $fetch 序列化且 ID 保持字符串', async () => {
    const fetcher = vi.fn()
      .mockResolvedValueOnce({ headerName: 'X-XSRF-TOKEN', token: 'csrf-write' })
      .mockResolvedValueOnce({ id: '9007199254740993' })
      .mockResolvedValueOnce({ records: [], total: 0, page: 0, size: 20, totalPages: 0 })
    const admin = createAdminService(fetcher, '/api')

    await admin.createCategory({ parentId: null, name: 'RFID & NFC', slug: 'rfid-nfc', sortOrder: 2, published: true })
    await admin.getProducts({ keyword: 'tag + sensor?', categoryId: '9007199254740993', published: false, page: 0, size: 20 })

    expect(fetcher.mock.calls[1]).toEqual(['/admin/categories', expect.objectContaining({
      method: 'POST', credentials: 'include', headers: { 'X-XSRF-TOKEN': 'csrf-write' }
    })])
    const query = fetcher.mock.calls[2]?.[1]?.query
    expect(withQuery('/admin/products', query as Record<string, string>)).toBe(
      '/admin/products?keyword=tag+%2B+sensor?&categoryId=9007199254740993&published=false&page=0&size=20'
    )
  })

  it('上传传递固定 purpose，CSV 使用认证 Blob 请求', async () => {
    const fetcher = vi.fn()
      .mockResolvedValueOnce({ headerName: 'X-XSRF-TOKEN', token: 'csrf-upload' })
      .mockResolvedValueOnce({ url: '/uploads/products/image.webp' })
      .mockResolvedValueOnce(new Blob(['publicNumber,status'], { type: 'text/csv' }))
    const admin = createAdminService(fetcher, '/api')
    const image = new File(['image'], 'tag.webp', { type: 'image/webp' })

    await admin.upload(image, 'PRODUCT_IMAGE')
    await admin.exportInquiries({ status: 'NEW', keyword: 'Buyer & Co' })

    const formData = fetcher.mock.calls[1]?.[1]?.body as FormData
    expect(formData.get('purpose')).toBe('PRODUCT_IMAGE')
    expect(formData.get('file')).toBe(image)
    expect(fetcher.mock.calls[2]?.[0]).toBe('/admin/inquiries/export.csv')
    expect(fetcher.mock.calls[2]?.[1]).toEqual(expect.objectContaining({ credentials: 'include', responseType: 'blob' }))
    expect(withQuery('/admin/inquiries/export.csv', fetcher.mock.calls[2]?.[1]?.query as Record<string, string>)).toBe(
      '/admin/inquiries/export.csv?status=NEW&keyword=Buyer+%26+Co'
    )
  })

  it.each([
    [401, 'Your session has expired.'],
    [409, 'Slug already exists.'],
    [413, 'File is too large.'],
    [429, 'Too many requests. Please try again later.']
  ])('把 %s 响应映射为可展示错误', async (statusCode, message) => {
    const fetcher = vi.fn().mockRejectedValue({ statusCode, data: { message: statusCode === 409 || statusCode === 413 ? message : 'internal' } })
    const admin = createAdminService(fetcher, '/api')
    await expect(admin.getCategories()).rejects.toMatchObject<Partial<AdminApiError>>({ statusCode, message })
  })

  it('普通管理请求遇到 401 清除 CSRF 并集中跳转，认证入口可显式禁止跳转', async () => {
    const onUnauthorized = vi.fn()
    const fetcher = vi.fn()
      .mockResolvedValueOnce({ headerName: 'X-XSRF-TOKEN', token: 'first' })
      .mockRejectedValueOnce({ statusCode: 401 })
      .mockResolvedValueOnce({ headerName: 'X-XSRF-TOKEN', token: 'second' })
      .mockResolvedValueOnce({ id: '2' })
      .mockRejectedValueOnce({ statusCode: 401 })
    const admin = createAdminService(fetcher, '/api', { onUnauthorized })

    await admin.getCsrf()
    await expect(admin.getCategories()).rejects.toMatchObject({ statusCode: 401 })
    expect(onUnauthorized).toHaveBeenCalledOnce()
    await admin.createCategory({ parentId: null, name: 'Tags', slug: 'tags', sortOrder: 0, published: true })
    expect(fetcher.mock.calls.filter(call => call[0] === '/admin/auth/csrf')).toHaveLength(2)

    await expect(admin.getSession({ redirectOnUnauthorized: false })).rejects.toMatchObject({ statusCode: 401 })
    expect(onUnauthorized).toHaveBeenCalledOnce()
  })

  it('登录凭据错误不触发会话过期导航', async () => {
    const onUnauthorized = vi.fn()
    const fetcher = vi.fn()
      .mockResolvedValueOnce({ headerName: 'X-XSRF-TOKEN', token: 'login' })
      .mockRejectedValueOnce({ statusCode: 401 })
    const admin = createAdminService(fetcher, '/api', { onUnauthorized })
    await expect(admin.login({ username: 'admin', password: 'wrong' })).rejects.toMatchObject({ statusCode: 401 })
    expect(onUnauthorized).not.toHaveBeenCalled()
  })

  it('退出无论请求结果都清除 CSRF，下一次写请求重新获取', async () => {
    const fetcher = vi.fn()
      .mockResolvedValueOnce({ headerName: 'X-XSRF-TOKEN', token: 'first' })
      .mockResolvedValueOnce(undefined)
      .mockResolvedValueOnce({ headerName: 'X-XSRF-TOKEN', token: 'second' })
      .mockResolvedValueOnce({ id: '2' })
    const admin = createAdminService(fetcher, '/api')
    await admin.logout()
    await admin.createCategory({ parentId: null, name: 'Tags', slug: 'tags', sortOrder: 0, published: true })
    expect(fetcher.mock.calls.filter(call => call[0] === '/admin/auth/csrf')).toHaveLength(2)
  })

  it('修改密码使用 PUT、内存 CSRF 与精确密码字段', async () => {
    const fetcher = vi.fn()
      .mockResolvedValueOnce({ headerName: 'X-XSRF-TOKEN', token: 'csrf-password' })
      .mockResolvedValueOnce(undefined)
    const admin = createAdminService(fetcher, '/api')

    await admin.changePassword({ currentPassword: 'Current-Secret-42!', newPassword: 'New-Secret-57!' })

    expect(fetcher.mock.calls[1]).toEqual(['/admin/auth/password', expect.objectContaining({
      method: 'PUT', credentials: 'include', headers: { 'X-XSRF-TOKEN': 'csrf-password' },
      body: { currentPassword: 'Current-Secret-42!', newPassword: 'New-Secret-57!' }
    })])
  })

  it('只接受单斜杠开头的安全站内重定向', () => {
    expect(safeAdminRedirect('/admin/products?published=true')).toBe('/admin/products?published=true')
    expect(safeAdminRedirect('//evil.example')).toBe('/admin')
    expect(safeAdminRedirect('https://evil.example')).toBe('/admin')
    expect(safeAdminRedirect(undefined)).toBe('/admin')
  })
})

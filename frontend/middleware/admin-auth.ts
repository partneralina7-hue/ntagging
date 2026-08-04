import { useAdminService } from '../services/admin'

/** 后台路由在客户端用真实 Session 检查，401 不能降级为空数据页面。 */
export default defineNuxtRouteMiddleware(async (to) => {
  if (import.meta.server) return
  try {
    await useAdminService().getSession({ redirectOnUnauthorized: false })
  } catch (error: unknown) {
    if ((error as { statusCode?: number }).statusCode !== 401) throw error
    const redirect = to.fullPath.startsWith('/') && !to.fullPath.startsWith('//') ? to.fullPath : '/admin'
    return navigateTo(`/admin/login?redirect=${encodeURIComponent(redirect)}`, { replace: true })
  }
})

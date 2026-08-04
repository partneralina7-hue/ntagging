import { setResponseHeader } from 'h3'

import { loadSitemapXml } from '../utils/sitemap'

export default defineEventHandler(async (event) => {
  const config = useRuntimeConfig(event)
  setResponseHeader(event, 'content-type', 'application/xml; charset=utf-8')
  return loadSitemapXml($fetch, String(config.apiBaseInternal), String(config.public.siteUrl))
})

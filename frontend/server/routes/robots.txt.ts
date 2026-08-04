import { setResponseHeader } from 'h3'

import { buildRobotsText } from '../utils/robots'

export default defineEventHandler((event) => {
  const config = useRuntimeConfig(event)
  setResponseHeader(event, 'content-type', 'text/plain; charset=utf-8')
  return buildRobotsText(String(config.public.siteUrl))
})

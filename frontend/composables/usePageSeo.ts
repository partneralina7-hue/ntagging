import type { MaybeRefOrGetter } from 'vue'
import { toValue } from 'vue'

import { buildCanonicalUrl } from '../utils/seo'

interface PageSeoOptions {
  title: MaybeRefOrGetter<string>
  description: MaybeRefOrGetter<string>
  path: MaybeRefOrGetter<string>
}

/** 公共页面 SEO 的单一入口，确保 title、description、canonical 与 Open Graph 保持一致。 */
export function usePageSeo(options: PageSeoOptions) {
  const config = useRuntimeConfig()
  const canonical = computed(() => buildCanonicalUrl(String(config.public.siteUrl), toValue(options.path)))
  useSeoMeta({
    title: () => toValue(options.title),
    description: () => toValue(options.description),
    ogTitle: () => toValue(options.title),
    ogDescription: () => toValue(options.description),
    ogType: 'website',
    ogUrl: () => canonical.value,
    ogSiteName: 'ntagging'
  })
  useHead(() => ({ link: [{ rel: 'canonical', href: canonical.value }] }))
  return { canonical }
}

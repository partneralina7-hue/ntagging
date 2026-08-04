import { normalizeSiteUrl } from '../../utils/seo'

export function buildRobotsText(siteUrl: string): string {
  return [
    'User-agent: *',
    'Allow: /',
    'Disallow: /admin',
    'Disallow: /admin/',
    'Disallow: /api/',
    `Sitemap: ${normalizeSiteUrl(siteUrl)}/sitemap.xml`,
    ''
  ].join('\n')
}

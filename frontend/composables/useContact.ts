const WHATSAPP_NUMBER = '8618175653911'
const WHATSAPP_ENDPOINT = 'https://api.whatsapp.com/send'

export interface WhatsAppContext {
  productName?: string
  sku?: string
  pageUrl?: string
}

/**
 * 构造唯一的 WhatsApp 联系入口。URLSearchParams 会负责转义商品名称和页面 URL 中的
 * 特殊字符，避免 `&`、`?` 或 `#` 被误解释成新的查询参数。
 */
export function buildWhatsAppUrl(context: WhatsAppContext = {}): string {
  const productName = context.productName?.trim()
  const sku = context.sku?.trim()
  const pageUrl = context.pageUrl?.trim()
  const text = productName && sku && pageUrl
    ? `Hello ntagging, I am interested in ${productName} (SKU: ${sku}). Page: ${pageUrl}`
    : 'Hello ntagging, I would like to discuss a product sourcing inquiry.'
  const query = new URLSearchParams({ phone: WHATSAPP_NUMBER, text })

  return `${WHATSAPP_ENDPOINT}?${query.toString()}`
}

export function useContact() {
  return {
    email: 'info@ntagging.com',
    emailUrl: 'mailto:info@ntagging.com',
    whatsappUrl: buildWhatsAppUrl()
  }
}

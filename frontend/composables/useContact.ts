const WHATSAPP_NUMBER = '8618175653911'
const WHATSAPP_ENDPOINT = 'https://api.whatsapp.com/send'

export interface WhatsAppContext {
  productName?: string
  sku?: string
  pageUrl?: string
}

/**
 * 构造唯一的 WhatsApp 联系入口。消息统一使用 encodeURIComponent 百分号编码，
 * 避免商品名称或页面 URL 中的 `&`、`?`、`#`、`+` 被误解释为查询参数。
 */
export function buildWhatsAppUrl(context: WhatsAppContext = {}): string {
  const productName = context.productName?.trim()
  const sku = context.sku?.trim()
  const pageUrl = context.pageUrl?.trim()
  const text = productName && sku && pageUrl
    ? `Hello ntagging, I am interested in ${productName} (SKU: ${sku}). Page: ${pageUrl}`
    : 'Hello ntagging, I would like to discuss a product sourcing inquiry.'
  // WhatsApp 对消息采用明确的 encodeURIComponent 百分号编码；不能依赖
  // URLSearchParams 将空格转换为 `+`，否则原始查询不满足外部联系链接契约。
  return `${WHATSAPP_ENDPOINT}?phone=${WHATSAPP_NUMBER}&text=${encodeURIComponent(text)}`
}

export function useContact() {
  return {
    email: 'info@ntagging.com',
    emailUrl: 'mailto:info@ntagging.com',
    whatsappUrl: buildWhatsAppUrl()
  }
}

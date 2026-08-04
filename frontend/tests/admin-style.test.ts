import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { describe, expect, it } from 'vitest'

describe('后台移动导航样式', () => {
  it('关闭时从键盘与读屏可访问树隐藏，桌面默认仍可用', () => {
    const css = readFileSync(fileURLToPath(new URL('../assets/css/main.css', import.meta.url)), 'utf8')
    expect(css).toMatch(/\.admin-sidebar\s*\{[^}]*visibility:\s*visible/i)
    expect(css).toMatch(/@media\s*\(max-width:\s*760px\)[\s\S]*?\.admin-sidebar\s*\{[^}]*visibility:\s*hidden[^}]*pointer-events:\s*none/i)
    expect(css).toMatch(/\.admin-sidebar--open\s*\{[^}]*visibility:\s*visible[^}]*pointer-events:\s*auto/i)
  })
})

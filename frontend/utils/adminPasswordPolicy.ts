/**
 * 管理员密码只接受 U+0021～U+007E。该集合既排除空格和非 ASCII，也保证字符数与 UTF-8
 * 字节数相同，从而在进入 BCrypt 前稳定满足其 72 字节上限。
 */
export function isStrongAdminPassword(password: string): boolean {
  if (password.length < 12 || password.length > 72) return false

  let uppercase = false
  let lowercase = false
  let digit = false
  let symbol = false
  for (const character of password) {
    const code = character.charCodeAt(0)
    if (code < 0x21 || code > 0x7e) return false
    uppercase ||= code >= 0x41 && code <= 0x5a
    lowercase ||= code >= 0x61 && code <= 0x7a
    digit ||= code >= 0x30 && code <= 0x39
    symbol ||= !(code >= 0x41 && code <= 0x5a)
      && !(code >= 0x61 && code <= 0x7a)
      && !(code >= 0x30 && code <= 0x39)
  }
  return uppercase && lowercase && digit && symbol
}

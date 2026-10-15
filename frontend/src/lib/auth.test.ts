import { describe, expect, it } from 'vitest'
import { afterLoginPath } from '../pages/LoginPage'

describe('afterLoginPath', () => {
  it('volta para a rota do app pedida', () => {
    expect(afterLoginPath('/settings')).toBe('/settings')
    expect(afterLoginPath('/jobs/123')).toBe('/jobs/123')
  })
  it('sem destino vai para o radar', () => {
    expect(afterLoginPath(null)).toBe('/radar')
  })
  it('não aceita outro site nem voltar ao login', () => {
    expect(afterLoginPath('//evil.example')).toBe('/radar')
    expect(afterLoginPath('https://evil.example')).toBe('/radar')
    expect(afterLoginPath('/login?next=/x')).toBe('/radar')
  })
})
import { describe, expect, it } from 'vitest'
import { afterLoginTarget } from '../pages/LoginPage'

describe('afterLoginTarget', () => {
  it('volta para a rota do app pedida', () => {
    expect(afterLoginTarget('/settings')).toBe('/app/#/settings')
  })
  it('sem destino vai para o radar', () => {
    expect(afterLoginTarget(null)).toBe('/app/#/radar')
  })
  it('não aceita redirecionamento para outro site', () => {
    expect(afterLoginTarget('//evil.example')).toBe('/app/#/radar')
    expect(afterLoginTarget('https://evil.example')).toBe('/app/#/radar')
  })
})
import { useEffect, useState } from 'react'
import { api } from '../api/client'
import type { LearnedFeature } from '../api/types'
import { Card } from './Card'

/** O que o ranking aprendeu com os 👍/👎 — transparente: quantos sinais e quantos pontos cada padrão vale. */
export function LearnedCard() {
  const [items, setItems] = useState<LearnedFeature[] | null>(null)

  useEffect(() => {
    api.learned().then(setItems).catch(() => setItems([]))
  }, [])

  const active = items?.filter((i) => i.points !== 0) ?? []
  const forming = items?.filter((i) => i.points === 0) ?? []

  return (
    <Card
      title="O que o ranking aprendeu com seus 👍/👎"
      description="Só padrões que se repetem (2 ou mais avaliações na mesma direção) mudam a nota, e o ajuste total fica entre −15 e +8 pontos. O motivo do 👎 decide o que aprender. Para desfazer, remova o 👍/👎 da vaga."
    >
      {!items && <p className="text-sm text-slate-400">Carregando…</p>}
      {items && items.length === 0 && (
        <p className="text-sm text-slate-400">Ainda nada. Avalie vagas com 👍/👎 no radar.</p>
      )}
      {active.length > 0 && (
        <ul className="space-y-1 text-sm">
          {active.map((i) => (
            <li key={i.key} className="flex items-center justify-between gap-3">
              <span className="text-slate-200">
                Vagas {i.label}
                <span className="ml-2 text-xs text-slate-500">
                  👍 {i.relevant} · 👎 {i.irrelevant}
                </span>
              </span>
              <span className={i.points > 0 ? 'text-emerald-300' : 'text-amber-300'}>
                {i.points > 0 ? '+' : ''}
                {i.points} pts
              </span>
            </li>
          ))}
        </ul>
      )}
      {forming.length > 0 && (
        <p className="mt-3 text-xs text-slate-500">
          Ainda sem efeito (poucos sinais ou sinais contrários): {forming.map((i) => i.label).join('; ')}.
        </p>
      )}
    </Card>
  )
}

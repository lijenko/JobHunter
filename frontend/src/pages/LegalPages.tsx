import { useEffect, useState, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { api, type AuthProviders } from '../api/client'
import type { Me } from '../api/types'
import { Button } from '../components/Button'

function useProviders() {
  const [providers, setProviders] = useState<AuthProviders | null>(null)
  useEffect(() => {
    api.providers().then(setProviders).catch(() => setProviders(null))
  }, [])
  return providers
}

function operator(p: AuthProviders | null) {
  return p?.operatorName?.trim() || 'o operador desta instância do Job Hunter'
}

function contact(p: AuthProviders | null): ReactNode {
  const email = p?.contactEmail?.trim()
  return email ? (
    <a className="text-sky-300 hover:underline" href={`mailto:${email}`}>
      {email}
    </a>
  ) : (
    'o e-mail de contato informado pelo operador'
  )
}

function LegalLayout({ title, version, children }: { title: string; version: string | undefined; children: ReactNode }) {
  return (
    <div className="mx-auto max-w-3xl px-4 py-10">
      <Link to="/login" className="text-sm text-slate-400 hover:text-white">
        ← Job Hunter
      </Link>
      <h1 className="mt-4 text-2xl font-semibold">{title}</h1>
      <p className="mt-1 text-sm text-slate-500">Versão {version ?? '—'}</p>
      <div className="legal mt-6 space-y-4 text-sm leading-relaxed text-slate-300 [&_h2]:mt-6 [&_h2]:text-base [&_h2]:font-semibold [&_h2]:text-slate-100 [&_li]:ml-5 [&_li]:list-disc">
        {children}
      </div>
    </div>
  )
}

export function TermsPage() {
  const p = useProviders()
  return (
    <LegalLayout title="Termos de uso" version={p?.termsVersion}>
      <p>
        O Job Hunter é um serviço de apoio à busca de emprego em tecnologia, operado por {operator(p)}. Ao criar uma
        conta, você concorda com estes termos e com a <Link className="text-sky-300 hover:underline" to="/privacy">política de privacidade</Link>.
      </p>
      <h2>1. O que o serviço faz</h2>
      <ul>
        <li>Reúne vagas publicadas em fontes públicas (portais e páginas de carreira) e mostra o link original de cada uma.</li>
        <li>Calcula uma nota de compatibilidade entre a vaga e o perfil que você informou, com a explicação dos critérios.</li>
        <li>Envia alertas e um resumo diário pelos canais que você configurar (Telegram ou e-mail).</li>
        <li>Ajuda a organizar as suas candidaturas.</li>
      </ul>
      <h2>2. O que o serviço não faz</h2>
      <ul>
        <li>Não se candidata a vagas por você nem fala com empresas em seu nome.</li>
        <li>Não garante que uma vaga continue aberta, que as informações publicadas pela fonte estejam corretas ou que você será contratado.</li>
        <li>A nota é uma estimativa automática de aderência ao seu perfil e objetivo, não uma avaliação da empresa nem uma chance de contratação.</li>
      </ul>
      <h2>3. Sua conta</h2>
      <ul>
        <li>Você é responsável pelas informações do seu perfil e por manter a sua senha em sigilo.</li>
        <li>Informe apenas dados verdadeiros sobre a sua experiência; o serviço não inventa nem completa experiências.</li>
        <li>Você pode baixar os seus dados e excluir a conta a qualquer momento em “Minha conta”.</li>
      </ul>
      <h2>4. Uso adequado</h2>
      <p>
        Não é permitido usar o serviço para coletar dados de terceiros, contornar limites técnicos, enviar conteúdo ilícito ou
        prejudicar o funcionamento do sistema. Contas que violarem estes termos podem ser suspensas.
      </p>
      <h2>5. Conteúdo de terceiros</h2>
      <p>
        As vagas pertencem às empresas e plataformas que as publicaram. A candidatura acontece sempre no site original,
        sujeita aos termos dele.
      </p>
      <h2>6. Disponibilidade e mudanças</h2>
      <p>
        O serviço pode passar por manutenção, mudanças ou interrupções, especialmente quando uma fonte de vagas muda ou deixa
        de estar acessível. Mudanças relevantes nestes termos serão avisadas e pedirão um novo aceite.
      </p>
      <h2>7. Contato</h2>
      <p>Dúvidas sobre estes termos: {contact(p)}.</p>
    </LegalLayout>
  )
}

export function PrivacyPage() {
  const p = useProviders()
  return (
    <LegalLayout title="Política de privacidade" version={p?.termsVersion}>
      <p>
        Esta política explica como {operator(p)} (controlador) trata os seus dados pessoais no Job Hunter, conforme a
        Lei Geral de Proteção de Dados (Lei 13.709/2018).
      </p>
      <h2>1. Dados que tratamos</h2>
      <ul>
        <li><strong>Conta:</strong> e-mail, nome (opcional), senha (guardada só como hash BCrypt) ou vínculo com o Google, datas de acesso.</li>
        <li><strong>Perfil profissional:</strong> objetivo, cargos desejados, locais, competências, experiências, pretensão salarial o texto extraído dos currículos que você enviar e as sugestões extraídas dele pela IA, se você usar esse recurso.</li>
        <li><strong>Configurações:</strong> regras de vagas, canal de notificação (ID do chat do Telegram) e horário do resumo.</li>
        <li><strong>Dado sensível (opcional):</strong> grupos de vagas afirmativas para os quais você é elegível, guardados somente com o seu consentimento específico, que pode ser revogado a qualquer momento (a revogação apaga a informação).</li>
        <li><strong>Uso do serviço:</strong> vagas favoritadas, descartadas, abertas e com link de candidatura clicado; avaliações 👍/👎; candidaturas e anotações; notificações enviadas.</li>
      </ul>
      <h2>2. Para que usamos e com qual base legal</h2>
      <ul>
        <li>Prestar o serviço que você pediu: calcular a compatibilidade, montar o radar, enviar alertas e organizar candidaturas (execução de contrato, art. 7º, V).</li>
        <li>Grupos de vagas afirmativas: somente para mostrar ou ocultar vagas desse tipo (consentimento específico, art. 11, I).</li>
        <li>Segurança da conta, prevenção de abuso e registros de auditoria (legítimo interesse, art. 7º, IX).</li>
        <li>Medir a qualidade das recomendações a partir dos seus rótulos 👍/👎, para melhorar o ranking (legítimo interesse).</li>
      </ul>
      <h2>3. Compartilhamento</h2>
      <p>
        Não vendemos os seus dados. Eles saem do sistema em dois casos: para entregar as notificações que você configurou
        (Telegram ou o provedor de e-mail usado pelo operador) e quando você clica em “Ler com IA” em um currículo. Nesse
        caso, o texto do currículo é enviado ao provedor de IA configurado pelo operador. Empresas e plataformas de vagas
        não recebem os seus dados: a candidatura é feita por você no site original.
      </p>
      <h2>4. Por quanto tempo</h2>
      <p>
        Os dados da conta ficam guardados enquanto ela existir. Ao excluir a conta, todos os dados pessoais acima são
        apagados; fica apenas um registro de auditoria sem o seu e-mail, indicando que a exclusão foi feita a seu pedido.
        As vagas são informações públicas e seguem a política de retenção do sistema.
      </p>
      <h2>5. Seus direitos</h2>
      <ul>
        <li>Acessar e levar os seus dados: “Minha conta” → “Baixar meus dados”.</li>
        <li>Corrigir: pelas telas de perfil e configurações.</li>
        <li>Revogar o consentimento do dado sensível: em Configurações.</li>
        <li>Excluir a conta e os dados: “Minha conta” → “Excluir conta”.</li>
        <li>Outros pedidos (informações sobre o tratamento, oposição, revisão): {contact(p)}.</li>
      </ul>
      <h2>6. Segurança</h2>
      <p>
        Senhas com hash BCrypt, sessão com proteção CSRF, limite de tentativas de login, isolamento entre contas (um usuário
        não acessa dados de outro) e acesso administrativo restrito ao operador.
      </p>
      <h2>7. Contato do encarregado</h2>
      <p>Pedidos e dúvidas sobre os seus dados: {contact(p)}.</p>
    </LegalLayout>
  )
}

export function TermsGate({ me, onAccepted }: { me: Me; onAccepted: () => void }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const accept = async () => {
    setBusy(true)
    try {
      await api.acceptTerms(me.termsVersion)
      onAccepted()
    } catch (e) {
      setError((e as Error).message)
      setBusy(false)
    }
  }
  return (
    <div className="mx-auto mt-16 max-w-lg rounded-xl border border-slate-800 bg-slate-900/60 p-6">
      <h1 className="text-lg font-semibold">Antes de continuar</h1>
      <p className="mt-2 text-sm text-slate-300">
        Para usar o Job Hunter, leia e aceite os{' '}
        <Link className="text-sky-300 hover:underline" to="/terms" target="_blank">
          termos de uso
        </Link>{' '}
        e a{' '}
        <Link className="text-sky-300 hover:underline" to="/privacy" target="_blank">
          política de privacidade
        </Link>{' '}
        (versão {me.termsVersion}).
      </p>
      {error && <p className="mt-2 text-sm text-red-300">{error}</p>}
      <div className="mt-4 flex gap-2">
        <Button onClick={accept} disabled={busy}>
          Li e aceito
        </Button>
        <Button
          variant="ghost"
          onClick={() => api.logout().finally(() => {
            window.location.hash = '#/login?logout'
            window.location.reload()
          })}
        >
          Sair
        </Button>
      </div>
    </div>
  )
}

import { Link } from 'react-router-dom'
import { useAuth } from '../features/auth/hooks/use-auth'
import './LandingPage.css'

const modules = [
  { title: 'Vidros', desc: 'Catálogo por espessura, acabamento e cor, com o preço do metro quadrado.' },
  { title: 'Kits', desc: 'Cada kit com cor, preço e a lista de componentes.' },
  { title: 'Indicadores', desc: 'Área disponível, situação do estoque e preço médio por espessura em gráficos.' },
  { title: 'Funcionários', desc: 'Convite por e-mail e perfis de administrador e vendedor.' },
]

export function LandingPage() {
  const { status } = useAuth()
  const isAuthenticated = status === 'authenticated'
  const actionLabel = isAuthenticated ? 'Ir para o Painel' : 'Entrar no sistema'
  const actionTo = isAuthenticated ? '/dashboard' : '/login'
  const brand = (
    <>
      <img src="/glazr-fav-icon.png" alt="" className="lp-brand__logo" /> Glazr
    </>
  )

  return (
    <div className="lp-root">
      <header className="lp-nav">
        <div className="lp-container lp-nav__inner">
          {isAuthenticated ? (
            <Link className="lp-brand" to="/" aria-label="Glazr — página inicial">{brand}</Link>
          ) : (
            <span className="lp-brand">{brand}</span>
          )}
          <Link to={actionTo} className="lp-btn lp-btn--ghost">{actionLabel}</Link>
        </div>
      </header>

      <main>
        <section className="lp-hero">
          <video className="lp-hero__video" autoPlay loop muted playsInline aria-hidden="true"
            poster="/hero-poster.jpg"
            src="/Glass_character_waving_hello_1080p_20260914105221.mp4" />
          <div className="lp-container lp-hero__inner">
            <h1 className="lp-hero__title">Estoque, vidros e kits da sua vidraçaria</h1>
            <p className="lp-hero__sub">
              Saiba quantos metros quadrados de cada vidro ainda há e registre o que sobra de cada corte.
            </p>
            <Link to={actionTo} className="lp-btn lp-btn--primary">{actionLabel}</Link>
          </div>
        </section>

        <section className="lp-section">
          <div className="lp-container">
            <h2 className="lp-section__title">Estoque de chapas em m²</h2>
            <p className="lp-section__text">
              Receba chapas, registre cortes e sobras úteis e veja quais vidros chegaram ao mínimo.
            </p>
            <img className="lp-screen" src="/tela-estoque.png" width="1060" height="792" loading="lazy"
              alt="Tela de estoque do Glazr com saldo, mínimo e situação de cada vidro" />
          </div>
        </section>

        <section className="lp-section lp-section--plain">
          <div className="lp-container">
            <h2 className="lp-section__title">Também no sistema</h2>
            <dl className="lp-modules">
              {modules.map((module) => (
                <div key={module.title}>
                  <dt>{module.title}</dt>
                  <dd>{module.desc}</dd>
                </div>
              ))}
            </dl>
          </div>
        </section>
      </main>

      <footer className="lp-footer">
        <div className="lp-container">© {new Date().getFullYear()} Glazr</div>
      </footer>
    </div>
  )
}

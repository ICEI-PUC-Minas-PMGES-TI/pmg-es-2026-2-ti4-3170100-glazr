import { Link } from 'react-router-dom'
import { useAuth } from '../features/auth/hooks/use-auth'
import { CutSimulator } from './CutSimulator'
import './LandingPage.css'

const stock = [
  { name: 'Vidro temperado', thickness: 8, area: 48.6, min: 20 },
  { name: 'Vidro temperado', thickness: 10, area: 33.2, min: 18 },
  { name: 'Vidro laminado verde', thickness: 8, area: 9.4, min: 15 },
  { name: 'Espelho', thickness: 4, area: 27, min: 12 },
  { name: 'Vidro fumê', thickness: 6, area: 7.1, min: 10 },
]

const glasses = [
  { name: 'Incolor, 8 mm de espessura', price: 'R$ 180 o m²', tone: 'clear' },
  { name: 'Verde, 10 mm de espessura', price: 'R$ 320 o m²', tone: 'green' },
  { name: 'Fumê, 6 mm de espessura', price: 'R$ 210 o m²', tone: 'smoke' },
  { name: 'Bronze, 8 mm de espessura', price: 'R$ 265 o m²', tone: 'bronze' },
]

const kits = [
  { name: 'Box de banheiro', price: 'R$ 890' },
  { name: 'Porta de correr', price: 'R$ 1.640' },
  { name: 'Guarda-corpo', price: 'R$ 2.300' },
]

const prices = [
  { thickness: '3 mm', value: 90 },
  { thickness: '4 mm', value: 140 },
  { thickness: '6 mm', value: 203 },
  { thickness: '8 mm', value: 255 },
  { thickness: '10 mm', value: 240 },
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
          <div className="lp-container">
            <div className="lp-hero__text">
              <h1 className="lp-hero__title">Estoque, vidros e kits da sua vidraçaria</h1>
              <p className="lp-hero__sub">
                Saiba quantos metros quadrados de cada vidro ainda há e registre o que sobra de cada corte.
              </p>
              <Link to={actionTo} className="lp-btn lp-btn--primary">{actionLabel}</Link>
            </div>
          </div>
        </section>

        <section className="lp-section">
          <div className="lp-container lp-split">
            <div>
              <h2 className="lp-section__title">Corte uma chapa</h2>
              <p className="lp-section__text">
                A chapa inteira tem 3 m por 2 m. Arraste para escolher o tamanho da peça e veja o que sobra.
              </p>
            </div>
            <div className="lp-panel">
              <CutSimulator />
            </div>
          </div>
        </section>

        <section className="lp-section lp-section--plain">
          <div className="lp-container lp-split lp-split--flip">
            <div>
              <h2 className="lp-section__title">Quanto vidro ainda tem</h2>
              <p className="lp-section__text">
                O estoque é medido em metros quadrados (m²): 1 m² é um pedaço de 1 m de largura por 1 m
                de altura. Quando um vidro fica abaixo do mínimo, é hora de comprar.
              </p>
            </div>
            <ul className="lp-panel lp-stock">
              {stock.map((item) => {
                const low = item.area <= item.min
                return (
                  <li key={`${item.name}-${item.thickness}`} className={low ? 'lp-stock__low' : undefined}>
                    <span className="lp-stock__name">
                      <strong>{item.name}</strong>
                      <span>{item.thickness} mm de espessura</span>
                    </span>
                    <span className="lp-stock__status">{low ? 'Precisa comprar' : 'Tem bastante'}</span>
                    <span className="lp-stock__track" aria-hidden="true">
                      <span className="lp-stock__bar" style={{ width: `${item.area * 2}%` }} />
                      <span className="lp-stock__min" style={{ left: `${item.min * 2}%` }} />
                    </span>
                    <span>Restam <strong>{item.area.toLocaleString('pt-BR')} m²</strong></span>
                    <span className="lp-stock__limit">mínimo: {item.min} m²</span>
                  </li>
                )
              })}
            </ul>
          </div>
        </section>

        <section className="lp-section">
          <div className="lp-container lp-split">
            <div>
              <h2 className="lp-section__title">Vidros e kits do catálogo</h2>
              <p className="lp-section__text">Cada vidro tem um preço por metro quadrado (m²). Cada kit tem um preço fechado.</p>
              <ul className="lp-kits">
                {kits.map((kit) => (
                  <li key={kit.name}><span>{kit.name}</span><strong>{kit.price}</strong></li>
                ))}
              </ul>
            </div>
            <ul className="lp-panes">
              {glasses.map((glass) => (
                <li key={glass.name} className={`lp-pane lp-pane--${glass.tone}`}>
                  <span>{glass.name}</span>
                  <strong>{glass.price}</strong>
                </li>
              ))}
            </ul>
          </div>
        </section>

        <section className="lp-section lp-section--plain">
          <div className="lp-container lp-split lp-split--flip">
            <div>
              <h2 className="lp-section__title">Vidro mais grosso custa mais</h2>
              <p className="lp-section__text">
                Preço médio de 1 m² conforme a espessura do vidro, em milímetros (mm). A tela de
                indicadores também mostra o estoque.
              </p>
            </div>
            <ul className="lp-panel lp-chart">
              {prices.map((price) => (
                <li key={price.thickness}>
                  <strong>R$ {price.value}</strong>
                  <span className="lp-chart__bar" style={{ height: `${price.value / 3}%` }} />
                  <span>{price.thickness}</span>
                </li>
              ))}
            </ul>
          </div>
        </section>
      </main>

      <footer className="lp-footer">
        <div className="lp-container">© {new Date().getFullYear()} Glazr. Os números desta página são de exemplo.</div>
      </footer>
    </div>
  )
}

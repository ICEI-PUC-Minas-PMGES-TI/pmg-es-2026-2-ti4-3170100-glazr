import { useState } from 'react'

const SHEET = { width: 3000, height: 2000 }
const MIN_USABLE = 300
const meters = (mm: number) => `${(mm / 1000).toLocaleString('pt-BR', { minimumFractionDigits: 2 })} m`
const m2 = (mm2: number) => `${(mm2 / 1_000_000).toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} m²`

export function CutSimulator() {
  const [width, setWidth] = useState(1800)
  const [height, setHeight] = useState(1200)

  const restRight = SHEET.width - width
  const restBottom = SHEET.height - height
  const piece = width * height
  const usable = (restRight >= MIN_USABLE ? restRight * SHEET.height : 0)
    + (restBottom >= MIN_USABLE ? width * restBottom : 0)
  const loss = SHEET.width * SHEET.height - piece - usable

  const box = (x: number, y: number, w: number, h: number, kind: string) =>
    w > 0 && h > 0 ? <rect className={`lp-cut__${kind}`} x={x} y={y} width={w} height={h} /> : null

  return (
    <div className="lp-cut">
      <svg viewBox={`0 0 ${SHEET.width} ${SHEET.height}`} role="img"
        aria-label={`Chapa com peça de ${meters(width)} por ${meters(height)}`}>
        {box(0, 0, width, height, 'piece')}
        {box(width, 0, restRight, SHEET.height, restRight >= MIN_USABLE ? 'usable' : 'loss')}
        {box(0, height, width, restBottom, restBottom >= MIN_USABLE ? 'usable' : 'loss')}
      </svg>
      <div className="lp-cut__panel">
        <label>
          Largura da peça: <strong>{meters(width)}</strong>
          <input type="range" min={300} max={SHEET.width} step={50} value={width}
            onChange={(event) => setWidth(Number(event.target.value))} />
        </label>
        <label>
          Altura da peça: <strong>{meters(height)}</strong>
          <input type="range" min={300} max={SHEET.height} step={50} value={height}
            onChange={(event) => setHeight(Number(event.target.value))} />
        </label>
        <dl>
          <div className="lp-cut__key--piece"><dt>Sua peça</dt><dd>{m2(piece)}</dd></div>
          <div className="lp-cut__key--usable"><dt>Sobra para usar depois</dt><dd>{m2(usable)}</dd></div>
          <div className="lp-cut__key--loss"><dt>Vai para o lixo</dt><dd>{m2(loss)}</dd></div>
        </dl>
      </div>
    </div>
  )
}

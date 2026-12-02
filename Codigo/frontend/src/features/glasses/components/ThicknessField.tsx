import { useId, useState } from 'react'
import { COMMON_THICKNESSES } from '../model/glass-options'

interface ThicknessFieldProps {
  value: number
  onChange: (value: number) => void
  disabled?: boolean
}

export function ThicknessField({ value, onChange, disabled = false }: Readonly<ThicknessFieldProps>) {
  const id = useId()
  const [customSelected, setCustomSelected] = useState(false)
  const custom = customSelected || !COMMON_THICKNESSES.some((thickness) => thickness === value)

  return <div>
    <label htmlFor={id}>Espessura (mm)</label>
      <select id={id} value={custom ? 'custom' : String(value)} disabled={disabled}
        onChange={(event) => {
          const useCustom = event.target.value === 'custom'
          setCustomSelected(useCustom)
          onChange(useCustom ? 0 : Number(event.target.value))
        }}>
        {COMMON_THICKNESSES.map((thickness) => <option key={thickness} value={thickness}>{thickness} mm</option>)}
        <option value="custom">Outra medida…</option>
      </select>
    {custom ? <label htmlFor={`${id}-custom`}>Espessura personalizada (mm)
      <input id={`${id}-custom`} type="number" required min="0.5" max="100" step="0.01"
        value={value || ''} disabled={disabled} onChange={(event) => onChange(Number(event.target.value))} />
    </label> : null}
  </div>
}

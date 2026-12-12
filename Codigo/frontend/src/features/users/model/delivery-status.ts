const LABELS: Record<string, string> = { PENDING: 'na fila', SENT: 'enviado', FAILED: 'falhou' }

export const deliveryLabel = (status: string | null) => LABELS[status ?? 'PENDING'] ?? status

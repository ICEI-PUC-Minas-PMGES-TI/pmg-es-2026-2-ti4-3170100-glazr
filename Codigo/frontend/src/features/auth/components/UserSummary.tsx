import { Link } from 'react-router-dom'
import { useEffect, useState } from 'react'
import { AlertTriangle, Boxes, Layers, Package, Shield, Users } from 'lucide-react'
import { useAuth } from '../hooks/use-auth'
import { canInviteEmployee } from '../../users/model/can-invite-employee'
import { listLowStockAlerts, type GlassStockSummary } from '../../inventory/api/inventory-api'
import './UserSummary.css'

export function UserSummary() {
  const { user } = useAuth()
  const [lowStock, setLowStock] = useState<ReadonlyArray<GlassStockSummary>>([])
  const [alertsUnavailable, setAlertsUnavailable] = useState(false)
  const [alertsLoading, setAlertsLoading] = useState(true)
  const canReadInventory = user?.permissions.includes('GLASS_READ') ?? false

  useEffect(() => {
    if (!canReadInventory) return
    let current = true
    void listLowStockAlerts()
      .then((items) => { if (current) setLowStock(items) })
      .catch(() => { if (current) setAlertsUnavailable(true) })
      .finally(() => { if (current) setAlertsLoading(false) })
    return () => { current = false }
  }, [canReadInventory])

  if (!user) return null

  const canReadUsers = user.permissions.includes('USER_READ')
  const canManageGlasses = user.permissions.includes('GLASS_READ') || user.permissions.includes('GLASS_CREATE')
  const canManageKits = user.permissions.includes('KIT_READ') || user.permissions.includes('KIT_CREATE')

  return (
    <section className="user-summary" aria-labelledby="welcome-title">
      <div className="user-summary__hero">
        <div>
          <h1 id="welcome-title">Olá, {user.displayName}</h1>
        </div>
      </div>

      <div className="user-summary__section">
        {canReadInventory ? <section className="inventory-dashboard" aria-labelledby="inventory-alerts-title">
          <div>
            <h2 id="inventory-alerts-title">Alertas de estoque</h2>
          </div>
          {alertsLoading ? <p role="status">Carregando alertas de estoque...</p> : null}
          {!alertsLoading && alertsUnavailable ? <p>Não foi possível consultar os alertas de estoque agora.</p> : null}
          {!alertsLoading && !alertsUnavailable && lowStock.length === 0 ? <p>Nenhum tipo de vidro atingiu o estoque mínimo.</p> : null}
          {!alertsLoading && !alertsUnavailable && lowStock.length > 0 ? <div className="inventory-dashboard__alerts">
            <span className="inventory-dashboard__alert-icon">
            <AlertTriangle size={20} aria-hidden="true" /></span>
            <p><strong>{lowStock.length} {lowStock.length === 1 ? 'tipo de vidro' : 'tipos de vidro'}</strong> {lowStock.length === 1 ? 'está' : 'estão'} no estoque mínimo ou abaixo dele.</p>
            <Link className="button button--secondary" to="/inventory">Ver estoque</Link>
          </div> : null}
        </section> : null}

        <h2 className="section-title">Módulos</h2>
        <div className="shortcut-grid">
          {canReadUsers || canInviteEmployee(user.permissions) ? (
            <Link to={canReadUsers ? '/admin/users' : '/admin/users/new'} className="shortcut-card">
              <div className="shortcut-card__header">
                <div className="shortcut-card__icon">
                  <Users size={20} strokeWidth={2} />
                </div>
              </div>
              <h3 className="shortcut-card__title">Funcionários</h3>
              <p className="shortcut-card__desc">
                Gerencie funcionários, envie convites de acesso e configure perfis de permissão.
              </p>
            </Link>
          ) : null}

          {canManageGlasses ? (
            <Link to="/glasses" className="shortcut-card">
              <div className="shortcut-card__header">
                <div className="shortcut-card__icon">
                  <Layers size={20} strokeWidth={2} />
                </div>
              </div>
              <h3 className="shortcut-card__title">Vidros</h3>
              <p className="shortcut-card__desc">
                Consulte e cadastre vidros por espessura, acabamento, cor e precificação por metro quadrado.
              </p>
            </Link>
          ) : null}

          {canReadInventory ? (
            <Link to="/inventory" className="shortcut-card">
              <div className="shortcut-card__header">
                <div className="shortcut-card__icon">
                  <Boxes size={20} strokeWidth={2} />
                </div>
              </div>
              <h3 className="shortcut-card__title">Estoque de chapas</h3>
              <p className="shortcut-card__desc">
                Acompanhe saldo em m², configure mínimos e registre recebimentos, cortes e sobras úteis.
              </p>
            </Link>
          ) : null}

          {canManageKits ? (
            <Link to="/admin/kits" className="shortcut-card">
              <div className="shortcut-card__header">
                <div className="shortcut-card__icon">
                  <Package size={20} strokeWidth={2} />
                </div>
              </div>
              <h3 className="shortcut-card__title">Kits</h3>
              <p className="shortcut-card__desc">
                Cadastre e consulte kits, com cor, preço e componentes.
              </p>
            </Link>
          ) : null}

          <Link to="/account/security" className="shortcut-card">
            <div className="shortcut-card__header">
              <div className="shortcut-card__icon">
                <Shield size={20} strokeWidth={2} />
              </div>
            </div>
            <h3 className="shortcut-card__title">Segurança da conta</h3>
            <p className="shortcut-card__desc">
              Altere sua senha local e gerencie a autenticação vinculada à sua conta Google.
            </p>
          </Link>
        </div>
      </div>
    </section>
  )
}

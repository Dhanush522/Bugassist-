import { useEffect } from 'react'
import { Icon } from './ui'

export function Modal({ title, icon, onClose, children, foot, wide }) {
  useEffect(() => {
    const h = (e) => { if (e.key === 'Escape') onClose() }
    window.addEventListener('keydown', h)
    return () => window.removeEventListener('keydown', h)
  }, [onClose])

  return (
    <div className="scrim" onMouseDown={(e) => { if (e.target === e.currentTarget) onClose() }}>
      <div className={'modal' + (wide ? ' wide' : '')}>
        <div className="mhead">
          {icon && <Icon name={icon} size={20} />}
          <h3 style={{ fontSize: 16 }}>{title}</h3>
          <button className="x" onClick={onClose}>×</button>
        </div>
        <div className="mbody">{children}</div>
        {foot && <div className="mfoot">{foot}</div>}
      </div>
    </div>
  )
}

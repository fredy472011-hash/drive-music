import { useState } from 'react';
import UpNextList from './UpNextList';

export default function QueueBento({ cola, favoritos, actualId, onElegir }) {
  const [tab, setTab] = useState('cola');
  const [filtroTexto, setFiltroTexto] = useState('');

  const fuente = tab === 'cola' ? cola : favoritos;
  const textoNormalizado = filtroTexto.trim().toLowerCase();
  const items = textoNormalizado
    ? (fuente || []).filter(
        (t) =>
          t.titulo.toLowerCase().includes(textoNormalizado) ||
          t.canal.toLowerCase().includes(textoNormalizado) ||
          t.etiqueta.toLowerCase().includes(textoNormalizado)
      )
    : fuente || [];

  return (
    <section className="bento-card queue-panel">
      <div className="queue-tabs">
        <button
          type="button"
          className={`queue-tab ${tab === 'cola' ? 'queue-tab--active' : ''}`}
          onClick={() => setTab('cola')}
        >
          Siguientes <span className="tab-pill">{cola?.length ?? 0}</span>
        </button>
        <button
          type="button"
          className={`queue-tab ${tab === 'favoritos' ? 'queue-tab--active' : ''}`}
          onClick={() => setTab('favoritos')}
        >
          Me gustaron <span className="tab-pill">{favoritos?.length ?? 0}</span>
        </button>
      </div>

      <input
        type="search"
        className="queue-search"
        placeholder="Filtrar por título o canal..."
        value={filtroTexto}
        onChange={(e) => setFiltroTexto(e.target.value)}
      />

      <UpNextList
        cola={items}
        actualId={actualId}
        vacioMensaje={
          tab === 'favoritos'
            ? 'Todavía no marcaste ningún video con Me gusta.'
            : 'No quedaron videos en esta vista. Tocá "Descubrir nuevos" arriba.'
        }
        onElegir={onElegir}
      />
    </section>
  );
}

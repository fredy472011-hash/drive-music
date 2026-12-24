const ETIQUETA_CAT = {
  AUTOS: 'Autos',
  MUSICA: 'Música',
  AUTOSUPERACION: 'Autosuperación',
};

export default function UpNextList({ cola, actualId, vacioMensaje, onElegir }) {
  if (!cola || cola.length === 0) {
    return (
      <div className="empty-queue">
        {vacioMensaje || 'No hay videos disponibles en esta vista.'}
      </div>
    );
  }

  return (
    <ul className="queue-list">
      {cola.map((track) => {
        const activo = track.id === actualId;
        return (
          <li key={track.id}>
            <button
              type="button"
              className={`queue-item ${activo ? 'queue-item--active' : ''}`}
              onClick={() => onElegir(track.id)}
            >
              <img
                src={`https://i.ytimg.com/vi/${track.youtubeId}/mqdefault.jpg`}
                alt=""
                className="queue-thumb"
                loading="lazy"
              />
              <div className="queue-info">
                <span className="queue-title">{track.titulo}</span>
                <span className="queue-meta">
                  {track.canal} · {ETIQUETA_CAT[track.categoria] || track.categoria}
                </span>
              </div>
            </button>
          </li>
        );
      })}
    </ul>
  );
}

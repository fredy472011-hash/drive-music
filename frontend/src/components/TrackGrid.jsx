const ETIQUETA_CAT = {
  POP: 'Pop',
  DRIFT_PHONK: 'Drift Phonk',
  PHONK_HOUSE: 'Phonk House',
  DARK_PHONK: 'Dark Phonk',
  SYNTH_PHONK: 'Synthwave',
  MIX_URBANO: 'Mix / Urbano',
};

export default function TrackGrid({
  tracks,
  actualId,
  reproduciendo = false,
  favoritosIds,
  onElegir,
  onLike,
}) {
  if (!tracks || tracks.length === 0) {
    return (
      <div className="empty-grid">
        No hay canciones nuevas en esta vista. Probá otro modo o tocá <strong>Descubrir para vos</strong>.
      </div>
    );
  }

  return (
    <div className="track-grid">
      {tracks.map((track) => {
        const esActual = track.id === actualId;
        const esFav = favoritosIds.has(track.id);

        return (
          <article
            key={track.id}
            className={`track-card ${esActual ? 'track-card--active' : ''}`}
          >
            <button
              type="button"
              className="track-cover-btn"
              onClick={() => onElegir(track.id)}
              aria-label={`Reproducir ${track.titulo}`}
            >
              <img
                src={`https://i.ytimg.com/vi/${track.youtubeId}/hqdefault.jpg`}
                alt=""
                className="track-cover"
                loading="lazy"
              />
              <span className="play-fab" aria-hidden="true">
                {esActual && reproduciendo ? (
                  <span className="eq-bars eq-bars--white">
                    <span />
                    <span />
                    <span />
                  </span>
                ) : (
                  '▶'
                )}
              </span>
              <span className="cover-badge">
                {ETIQUETA_CAT[track.categoria] || track.categoria}
              </span>
            </button>

            <div className="track-card-body">
              <button
                type="button"
                className="track-title-btn"
                onClick={() => onElegir(track.id)}
                title={track.titulo}
              >
                {track.titulo}
              </button>
              {track.etiqueta ? (
                <span className="track-reason" title={track.etiqueta}>
                  {track.etiqueta}
                </span>
              ) : null}
              <div className="track-subrow">
                <span className="track-artist" title={track.artista}>
                  {track.artista}
                </span>
                <button
                  type="button"
                  className={`icon-heart ${esFav ? 'icon-heart--active' : ''}`}
                  aria-pressed={esFav}
                  onClick={() => onLike(track.id)}
                  title={esFav ? 'Quitar de tus Me gusta' : 'Agregar a tus Me gusta'}
                  aria-label={`${esFav ? 'Quitar de tus Me gusta' : 'Me gusta'} ${track.titulo}`}
                >
                  ♥
                </button>
              </div>
            </div>
          </article>
        );
      })}
    </div>
  );
}

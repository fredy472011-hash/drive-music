function formatearTiempo(seg) {
  if (!seg || Number.isNaN(seg) || seg <= 0) return '0:00';
  const total = Math.floor(seg);
  const min = Math.floor(total / 60);
  const s = total % 60;
  return `${min}:${s < 10 ? '0' : ''}${s}`;
}

export default function PlayerBar({
  actual,
  reproduciendo,
  progreso,
  volumen,
  silenciado,
  verVideo,
  procesando,
  puedeAnterior,
  onTogglePlay,
  onAnterior,
  onSeek,
  onVolumenChange,
  onToggleMute,
  onVoto,
  onToggleVideo,
}) {
  const { current, duration } = progreso;
  const pct = duration > 0 ? Math.min(100, (current / duration) * 100) : 0;

  function manejarClickBarra(e) {
    if (!duration || duration <= 0) return;
    const rect = e.currentTarget.getBoundingClientRect();
    const ratio = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
    onSeek(ratio * duration);
  }

  return (
    <footer className="player-bar" aria-label="Barra de reproducción">
      <div className="pb-left">
        {actual ? (
          <>
            <img
              src={`https://i.ytimg.com/vi/${actual.youtubeId}/mqdefault.jpg`}
              alt=""
              className="pb-thumb"
            />
            <div className="pb-meta">
              <div className="pb-title" title={actual.titulo}>
                {actual.titulo}
              </div>
              <div className="pb-artist">{actual.artista}</div>
            </div>
            <button
              type="button"
              className="pb-action pb-like"
              disabled={procesando}
              onClick={() => onVoto('LIKE')}
              title="Me gusta (+3 artista, +2 estilo)"
            >
              ♥
            </button>
            <button
              type="button"
              className="pb-action pb-dislike"
              disabled={procesando}
              onClick={() => onVoto('DISLIKE')}
              title="No es lo mío"
            >
              ✕
            </button>
          </>
        ) : (
          <span className="pb-empty">Elegí una canción para reproducir</span>
        )}
      </div>

      <div className="pb-center">
        <div className="pb-controls">
          <button
            type="button"
            className="pb-next-btn"
            disabled={!puedeAnterior || procesando}
            onClick={onAnterior}
            title="Canción anterior"
            aria-label="Canción anterior"
          >
            ⏮
          </button>
          <button
            type="button"
            className="pb-play-btn"
            disabled={!actual}
            onClick={onTogglePlay}
            title={reproduciendo ? 'Pausar' : 'Reproducir'}
          >
            {reproduciendo ? '❚❚' : '▶'}
          </button>
          <button
            type="button"
            className="pb-next-btn"
            disabled={!actual || procesando}
            onClick={() => onVoto('SKIP')}
            title="Siguiente recomendada"
          >
            ⏭ Siguiente
          </button>
        </div>

        <div className="pb-progress-row">
          <span className="pb-time">{formatearTiempo(current)}</span>
          <div className="pb-bar" onClick={manejarClickBarra} role="presentation">
            <div className="pb-bar-fill" style={{ width: `${pct}%` }} />
          </div>
          <span className="pb-time">{formatearTiempo(duration)}</span>
        </div>
      </div>

      <div className="pb-right">
        <div className="volume-box" title="Volumen">
          <button
            type="button"
            className="pb-action"
            onClick={onToggleMute}
            aria-label={silenciado ? 'Activar sonido' : 'Silenciar'}
          >
            {silenciado || volumen === 0 ? '🔇' : volumen < 50 ? '🔉' : '🔊'}
          </button>
          <input
            type="range"
            min="0"
            max="100"
            value={silenciado ? 0 : volumen}
            onChange={(e) => onVolumenChange(Number(e.target.value))}
            className="volume-slider"
            aria-label="Control de volumen"
          />
        </div>

        <button
          type="button"
          className={`pb-video-btn ${verVideo ? 'pb-video-btn--active' : ''}`}
          onClick={onToggleVideo}
        >
          {verVideo ? 'Ocultar video' : 'Ver video'}
        </button>
        {actual ? (
          <a
            className="pb-yt-link"
            href={`https://www.youtube.com/watch?v=${actual.youtubeId}`}
            target="_blank"
            rel="noreferrer"
          >
            YouTube ↗
          </a>
        ) : null}
      </div>
    </footer>
  );
}

import { useState } from 'react';

function formatearTiempo(seg) {
  if (!seg || Number.isNaN(seg) || seg <= 0) return '0:00';
  const total = Math.floor(seg);
  const min = Math.floor(total / 60);
  const s = total % 60;
  return `${min}:${s < 10 ? '0' : ''}${s}`;
}

export default function PlayerBar({
  actual,
  esFavorito = false,
  reproduciendo,
  buffering = false,
  progreso,
  volumen,
  silenciado,
  verVideo,
  procesando,
  puedeAnterior,
  onAbrirReproductor,
  onTogglePlay,
  onAnterior,
  onSeek,
  onVolumenChange,
  onToggleMute,
  onToggleLike,
  onVoto,
  onToggleVideo,
}) {
  const { current, duration } = progreso;
  const [arrastrando, setArrastrando] = useState(false);
  const [valorDrag, setValorDrag] = useState(0);

  const duracionMax = duration > 0 ? Math.floor(duration) : 0;
  const tiempoMostrado = arrastrando ? valorDrag : Math.min(current || 0, duration || current || 0);
  const pct = duracionMax > 0 ? Math.min(100, Math.max(0, (tiempoMostrado / duracionMax) * 100)) : 0;

  function iniciarArrastre() {
    if (duracionMax <= 0) return;
    setArrastrando(true);
    setValorDrag(current || 0);
  }

  function cambiarArrastre(e) {
    const val = Number(e.target.value);
    setValorDrag(val);
    if (!arrastrando && duracionMax > 0) {
      onSeek(val);
    }
  }

  function finalizarArrastre() {
    if (!arrastrando) return;
    setArrastrando(false);
    if (duracionMax > 0) {
      onSeek(valorDrag);
    }
  }

  function saltarSegundos(delta) {
    if (!actual || duracionMax <= 0) return;
    const destino = Math.max(0, Math.min(duracionMax, (current || 0) + delta));
    onSeek(destino);
  }

  return (
    <footer className="player-bar" aria-label="Barra de reproducción">
      <div className="pb-left">
        {actual ? (
          <>
            <button
              type="button"
              className="pb-track-trigger"
              onClick={onAbrirReproductor}
              title="Abrir reproductor"
              aria-label={`Abrir reproductor de ${actual.titulo}`}
            >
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
            </button>
            <button
              type="button"
              className={`pb-action pb-like ${esFavorito ? 'pb-like--active' : ''}`}
              aria-pressed={esFavorito}
              onClick={onToggleLike}
              title={esFavorito ? 'Quitar de tus Me gusta (F)' : 'Agregar a tus Me gusta (F)'}
              aria-label={esFavorito ? 'Quitar de tus Me gusta' : 'Agregar a tus Me gusta'}
            >
              ♥
            </button>
            <button
              type="button"
              className="pb-action pb-dislike"
              disabled={procesando}
              onClick={() => onVoto('DISLIKE')}
              title="No es lo mío"
              aria-label="No es lo mío"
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
            className="pb-icon-btn"
            disabled={!puedeAnterior || procesando}
            onClick={onAnterior}
            title="Canción anterior (P)"
            aria-label="Canción anterior"
          >
            ⏮
          </button>
          <button
            type="button"
            className="pb-seek-step pb-seek-back"
            disabled={!actual || duracionMax <= 0}
            onClick={() => saltarSegundos(-10)}
            title="Retroceder 10 segundos (J o ←)"
            aria-label="Retroceder 10 segundos"
          >
            -10s
          </button>
          <button
            type="button"
            className={`pb-play-btn ${buffering ? 'pb-play-btn--buffering' : ''}`}
            disabled={!actual}
            onClick={onTogglePlay}
            title={reproduciendo ? 'Pausar (Espacio o K)' : 'Reproducir (Espacio o K)'}
            aria-label={reproduciendo ? 'Pausar' : 'Reproducir'}
          >
            {reproduciendo ? '❚❚' : '▶'}
          </button>
          <button
            type="button"
            className="pb-seek-step"
            disabled={!actual || duracionMax <= 0}
            onClick={() => saltarSegundos(10)}
            title="Adelantar 10 segundos (L o →)"
            aria-label="Adelantar 10 segundos"
          >
            +10s
          </button>
          <button
            type="button"
            className="pb-next-btn"
            disabled={!actual || procesando}
            onClick={() => onVoto('SKIP')}
            title="Siguiente recomendada (N)"
            aria-label="Siguiente recomendada"
          >
            <span aria-hidden="true">⏭</span>
            <span className="pb-next-label"> Siguiente</span>
          </button>
        </div>

        <div className="pb-progress-row">
          <span className="pb-time">{formatearTiempo(tiempoMostrado)}</span>
          <input
            type="range"
            className="pb-seek-slider"
            min={0}
            max={duracionMax > 0 ? duracionMax : 100}
            step={1}
            value={Math.min(Math.floor(tiempoMostrado), duracionMax > 0 ? duracionMax : 100)}
            disabled={!actual || duracionMax <= 0}
            style={{ '--seek-pct': `${pct}%` }}
            onPointerDown={iniciarArrastre}
            onTouchStart={iniciarArrastre}
            onChange={cambiarArrastre}
            onPointerUp={finalizarArrastre}
            onTouchEnd={finalizarArrastre}
            onKeyUp={finalizarArrastre}
            aria-label="Adelantar o retroceder canción"
          />
          <span className="pb-time pb-time-total">{formatearTiempo(duracionMax)}</span>
        </div>
      </div>

      <div className="pb-right">
        <div className="volume-box" title="Volumen (M para silenciar)">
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
          title="Alternar modo video o solo audio sin cortar la música (V)"
        >
          {verVideo ? 'Solo audio' : 'Ver video'}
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

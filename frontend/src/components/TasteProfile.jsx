const ITEMS = [
  { id: 'POP', label: 'Pop' },
  { id: 'MIX_URBANO', label: 'Mix / Urbano' },
  { id: 'SYNTH_PHONK', label: 'Synthwave' },
  { id: 'DRIFT_PHONK', label: 'Drift Phonk' },
  { id: 'PHONK_HOUSE', label: 'Phonk House' },
  { id: 'DARK_PHONK', label: 'Dark Phonk' },
];

export default function TasteProfile({
  afinidad,
  artistasFavoritos,
  temasSesion = 0,
  totalFavoritos = 0,
  minutosEscuchadosTotales = 0,
  topEscuchadas = [],
  onBuscarArtista,
  onElegirCancion,
}) {
  const valores = ITEMS.map((item) => Math.max(0, afinidad?.[item.id] ?? 0));
  const maxVal = Math.max(4, ...valores);

  const ordenados = [...ITEMS]
    .map((it) => ({ ...it, score: afinidad?.[it.id] ?? 0 }))
    .filter((it) => it.score > 0)
    .sort((a, b) => b.score - a.score);

  const adnTexto =
    ordenados.length >= 2
      ? `${ordenados[0].label} & ${ordenados[1].label}`
      : ordenados.length === 1
        ? ordenados[0].label
        : 'Explorando tu estilo';

  return (
    <div className="sidebar-taste">
      <div className="dna-box">
        <div className="dna-title">Tu ADN musical</div>
        <div className="dna-vibe">{adnTexto}</div>
        <div className="dna-stats">
          <span>{totalFavoritos} favoritos</span>
          <span>·</span>
          <span>{temasSesion} en esta sesión</span>
          {minutosEscuchadosTotales > 0 ? (
            <>
              <span>·</span>
              <span>{minutosEscuchadosTotales} min</span>
            </>
          ) : null}
        </div>
      </div>

      <div className="sidebar-section-title">Tus gustos</div>
      <div className="taste-bars">
        {ITEMS.map((item) => {
          const score = afinidad?.[item.id] ?? 0;
          const pct = Math.max(4, Math.min(100, Math.round((Math.max(0, score) / maxVal) * 100)));

          return (
            <div key={item.id} className="taste-row">
              <div className="taste-label-row">
                <span>{item.label}</span>
                <span className="taste-score">{score > 0 ? `+${score}` : score}</span>
              </div>
              <div className="taste-track">
                <div className="taste-fill" style={{ width: `${pct}%` }} />
              </div>
            </div>
          );
        })}
      </div>

      {artistasFavoritos && artistasFavoritos.length > 0 ? (
        <div className="fav-artists">
          <div className="sidebar-section-title">Artistas que te gustan</div>
          <div className="artist-tags">
            {artistasFavoritos.map((art) => (
              <button
                key={art}
                type="button"
                className="artist-tag artist-tag--btn"
                onClick={() => onBuscarArtista && onBuscarArtista(art)}
                title={`Buscar canciones de ${art}`}
              >
                {art}
              </button>
            ))}
          </div>
        </div>
      ) : null}

      {topEscuchadas && topEscuchadas.length > 0 ? (
        <div className="top-listened">
          <div className="sidebar-section-title">Más escuchadas</div>
          <div className="top-listened-list">
            {topEscuchadas.slice(0, 3).map((item) => {
              const segs = item.segundosEscuchados || 0;
              const minTexto = segs < 60 ? '<1 min' : `${Math.max(1, Math.round(segs / 60))} min`;
              return (
                <button
                  key={item.id}
                  type="button"
                  className="top-listened-item"
                  onClick={() => onElegirCancion && onElegirCancion(item.id)}
                  title={`Reproducir ${item.titulo}`}
                >
                  <span className="top-listened-meta">
                    <span className="top-listened-title">{item.titulo}</span>
                    <span className="top-listened-artist">{item.artista}</span>
                  </span>
                  <span className="top-listened-min">{minTexto}</span>
                </button>
              );
            })}
          </div>
        </div>
      ) : null}
    </div>
  );
}

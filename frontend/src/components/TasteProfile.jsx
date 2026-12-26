const ITEMS = [
  { id: 'POP', label: 'Pop' },
  { id: 'MIX_URBANO', label: 'Mix / Urbano' },
  { id: 'SYNTH_PHONK', label: 'Synthwave' },
  { id: 'DRIFT_PHONK', label: 'Drift Phonk' },
  { id: 'PHONK_HOUSE', label: 'Phonk House' },
  { id: 'DARK_PHONK', label: 'Dark Phonk' },
];

export default function TasteProfile({ afinidad, artistasFavoritos }) {
  const valores = ITEMS.map((item) => Math.max(0, afinidad?.[item.id] ?? 0));
  const maxVal = Math.max(4, ...valores);

  return (
    <div className="sidebar-taste">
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
              <span key={art} className="artist-tag">
                {art}
              </span>
            ))}
          </div>
        </div>
      ) : null}
    </div>
  );
}

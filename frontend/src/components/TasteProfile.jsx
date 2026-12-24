const ITEMS = [
  { id: 'AUTOS', label: 'Autos', color: '#f59e0b' },
  { id: 'MUSICA', label: 'Música', color: '#3b82f6' },
  { id: 'AUTOSUPERACION', label: 'Autosuperación', color: '#10b981' },
];

export default function TasteProfile({ afinidad, totalCatalogo }) {
  const valores = ITEMS.map((item) => Math.max(0, afinidad?.[item.id] ?? 0));
  const maxVal = Math.max(6, ...valores);

  return (
    <section className="bento-card taste-card" aria-label="Perfil de gustos">
      <div className="panel-header">
        <h3>Tu radar de gustos</h3>
        <span className="queue-count">{totalCatalogo || 0} videos</span>
      </div>

      <div className="taste-bars">
        {ITEMS.map((item) => {
          const score = afinidad?.[item.id] ?? 0;
          const pct = Math.max(6, Math.min(100, Math.round((Math.max(0, score) / maxVal) * 100)));

          return (
            <div key={item.id} className="taste-row">
              <div className="taste-label-row">
                <span>{item.label}</span>
                <span className="taste-score">{score > 0 ? `+${score}` : score}</span>
              </div>
              <div className="taste-track">
                <div
                  className="taste-fill"
                  style={{ width: `${pct}%`, backgroundColor: item.color }}
                />
              </div>
            </div>
          );
        })}
      </div>
    </section>
  );
}

export const CATEGORIAS = [
  { id: '', label: 'Todo' },
  { id: 'POP', label: 'Pop' },
  { id: 'MIX_URBANO', label: 'Mix / Urbano' },
  { id: 'SYNTH_PHONK', label: 'Synthwave' },
  { id: 'DRIFT_PHONK', label: 'Drift Phonk' },
  { id: 'PHONK_HOUSE', label: 'Phonk House' },
  { id: 'DARK_PHONK', label: 'Dark Phonk' },
];

export default function CategoryFilter({ activa, afinidad, onSelect }) {
  return (
    <div className="category-bar" role="tablist" aria-label="Filtrar por subgénero">
      {CATEGORIAS.map((cat) => {
        const esActiva = activa === cat.id;
        const puntaje = cat.id ? afinidad?.[cat.id] ?? 0 : null;

        return (
          <button
            key={cat.id || 'ALL'}
            type="button"
            role="tab"
            aria-selected={esActiva}
            className={`chip ${esActiva ? 'chip--active' : ''}`}
            onClick={() => onSelect(cat.id)}
          >
            <span>{cat.label}</span>
            {puntaje !== null && puntaje > 0 ? (
              <span className="chip-score">+{puntaje}</span>
            ) : null}
          </button>
        );
      })}
    </div>
  );
}

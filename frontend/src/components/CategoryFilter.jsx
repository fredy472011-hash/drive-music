export const CATEGORIAS = [
  { id: '', label: 'Todo' },
  { id: 'AUTOS', label: 'Autos' },
  { id: 'MUSICA', label: 'Música' },
  { id: 'AUTOSUPERACION', label: 'Autosuperación' },
];

export default function CategoryFilter({ activa, afinidad, onSelect }) {
  return (
    <div className="category-bar" role="tablist" aria-label="Filtrar por categoría">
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
            {puntaje !== null && puntaje !== 0 ? (
              <span className="chip-score">{puntaje > 0 ? `+${puntaje}` : puntaje}</span>
            ) : null}
          </button>
        );
      })}
    </div>
  );
}

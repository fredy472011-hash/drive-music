const ETIQUETA_CAT = {
  POP: 'Pop',
  DRIFT_PHONK: 'Drift Phonk',
  PHONK_HOUSE: 'Phonk House',
  DARK_PHONK: 'Dark Phonk',
  SYNTH_PHONK: 'Synthwave',
  MIX_URBANO: 'Mix / Urbano',
};

const GENEROS_ORDEN = [
  { id: 'POP', label: 'Pop' },
  { id: 'MIX_URBANO', label: 'Mix / Urbano' },
  { id: 'SYNTH_PHONK', label: 'Synthwave' },
  { id: 'DRIFT_PHONK', label: 'Drift Phonk' },
  { id: 'PHONK_HOUSE', label: 'Phonk House' },
  { id: 'DARK_PHONK', label: 'Dark Phonk' },
];

function formatearTiempoEscucha(segundos) {
  const segs = Math.max(0, Math.round(segundos || 0));
  if (segs < 60) return `${segs}s`;
  const min = Math.floor(segs / 60);
  const rest = segs % 60;
  return `${min}m ${String(rest).padStart(2, '0')}s`;
}

export default function TopListenedView({
  topEscuchadas = [],
  minutosEscuchadosTotales = 0,
  totalFavoritos = 0,
  temasSesion = 1,
  afinidad = {},
  artistasFavoritos = [],
  actualId,
  reproduciendo = false,
  favoritosIds = new Set(),
  onElegir,
  onLike,
  onBuscarArtista,
  onIrInicio,
  onIrFavoritos,
}) {
  const ordenadosAfinidad = [...GENEROS_ORDEN]
    .map((g) => ({ ...g, score: afinidad?.[g.id] ?? 0 }))
    .filter((g) => g.score > 0)
    .sort((a, b) => b.score - a.score);

  const adnTexto =
    ordenadosAfinidad.length >= 2
      ? `${ordenadosAfinidad[0].label} & ${ordenadosAfinidad[1].label}`
      : ordenadosAfinidad.length === 1
        ? ordenadosAfinidad[0].label
        : 'Explorando tu estilo';

  const sumaSegundosTop = (topEscuchadas || []).reduce(
    (acc, item) => acc + Math.max(0, item?.segundosEscuchados || 0),
    0
  );

  let tiempoTotalTexto = '0 min';
  if (minutosEscuchadosTotales > 0) {
    tiempoTotalTexto = `${minutosEscuchadosTotales} min`;
  } else if (sumaSegundosTop > 0) {
    tiempoTotalTexto =
      sumaSegundosTop < 60 ? '<1 min' : `${Math.round(sumaSegundosTop / 60)} min`;
  }

  return (
    <div className="top-view">
      <div className="top-summary-card">
        <div className="top-summary-head">
          <div>
            <span className="dna-title">Tu actividad &amp; ADN musical</span>
            <h4 className="top-summary-dna">{adnTexto}</h4>
          </div>
        </div>

        <div className="top-kpi-grid">
          <div className="top-kpi-card">
            <span className="top-kpi-label">Tiempo total</span>
            <span className="top-kpi-val">{tiempoTotalTexto}</span>
          </div>
          <div className="top-kpi-card">
            <span className="top-kpi-label">Favoritos</span>
            <span className="top-kpi-val">{totalFavoritos} Me gusta</span>
          </div>
          <div className="top-kpi-card">
            <span className="top-kpi-label">Sesión actual</span>
            <span className="top-kpi-val">{temasSesion} en sesión</span>
          </div>
        </div>

        {artistasFavoritos && artistasFavoritos.length > 0 ? (
          <div className="top-summary-artists">
            <span className="top-summary-sub">Artistas frecuentes</span>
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
      </div>

      {!topEscuchadas || topEscuchadas.length === 0 ? (
        <div className="top-empty-box">
          <p>
            Todavía no hay minutos registrados. Reproducí cualquier canción al menos 15 segundos
            para armar tu ranking real y alimentar las recomendaciones con Gemini IA.
          </p>
          <div className="top-empty-actions">
            <button type="button" className="btn-spotify" onClick={onIrInicio}>
              Explorar recomendaciones
            </button>
            <button type="button" className="btn-dark" onClick={onIrFavoritos}>
              Ir a mis Me gusta
            </button>
          </div>
        </div>
      ) : (
        <ol className="top-rank-list">
          {topEscuchadas.slice(0, 12).map((item, idx) => {
            const posicion = idx + 1;
            const esActual = item.id === actualId;
            const esFav = favoritosIds.has(item.id);
            const catLabel = item.categoria ? ETIQUETA_CAT[item.categoria] || item.categoria : '';

            return (
              <li
                key={item.id}
                className={`top-rank-row ${esActual ? 'top-rank-row--active' : ''}`}
              >
                <button
                  type="button"
                  className="top-rank-play"
                  onClick={() => onElegir && onElegir(item.id)}
                  title={`Reproducir ${item.titulo}`}
                >
                  <span className={`top-rank-num ${posicion <= 3 ? 'top-rank-num--top' : ''}`}>
                    #{posicion}
                  </span>

                  <div className="top-rank-thumb-wrap">
                    <img
                      src={`https://i.ytimg.com/vi/${item.youtubeId}/mqdefault.jpg`}
                      alt=""
                      className="top-rank-thumb"
                      loading="lazy"
                    />
                    {esActual && reproduciendo ? (
                      <span className="top-rank-playing" aria-hidden="true">
                        <span className="eq-bars eq-bars--white">
                          <span />
                          <span />
                          <span />
                        </span>
                      </span>
                    ) : null}
                  </div>

                  <div className="top-rank-info">
                    <div className="top-rank-title-line">
                      <span className="top-rank-title">{item.titulo}</span>
                    </div>
                    <div className="top-rank-meta-line">
                      <span className="top-rank-artist">{item.artista}</span>
                      {catLabel ? <span className="top-rank-cat">{catLabel}</span> : null}
                    </div>
                  </div>
                </button>

                <div className="top-rank-right">
                  <div className="top-rank-time">
                    <span className="top-rank-duration">
                      {formatearTiempoEscucha(item.segundosEscuchados)}
                    </span>
                    {item.reproducciones > 0 ? (
                      <span className="top-rank-plays">{item.reproducciones}x</span>
                    ) : null}
                  </div>

                  <button
                    type="button"
                    className={`icon-heart ${esFav ? 'icon-heart--active' : ''}`}
                    aria-pressed={esFav}
                    onClick={() => onLike && onLike(item.id)}
                    title={esFav ? 'Quitar de tus Me gusta' : 'Agregar a tus Me gusta'}
                    aria-label={`${esFav ? 'Quitar de tus Me gusta' : 'Me gusta'} ${item.titulo}`}
                  >
                    ♥
                  </button>
                </div>
              </li>
            );
          })}
        </ol>
      )}
    </div>
  );
}

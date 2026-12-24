import { useCallback, useEffect, useState } from 'react';
import { agregarTrack, obtenerEstado, votarTrack } from './api/tracksApi';
import AddTrackForm from './components/AddTrackForm';
import CategoryFilter from './components/CategoryFilter';
import UpNextList from './components/UpNextList';
import YouTubePlayer from './components/YouTubePlayer';

const ETIQUETA_CAT = {
  AUTOS: 'Autos',
  MUSICA: 'Música',
  AUTOSUPERACION: 'Autosuperación',
};

export default function App() {
  const [categoria, setCategoria] = useState('');
  const [estado, setEstado] = useState({ actual: null, cola: [], afinidad: {} });
  const [cargando, setCargando] = useState(true);
  const [procesandoVoto, setProcesandoVoto] = useState(false);
  const [error, setError] = useState('');

  const cargarEstado = useCallback(async (cat, actualId) => {
    setCargando(true);
    setError('');
    try {
      const data = await obtenerEstado(cat, actualId);
      setEstado(data);
    } catch (err) {
      setError(err.message || 'No se pudo conectar con el backend');
    } finally {
      setCargando(false);
    }
  }, []);

  useEffect(() => {
    cargarEstado('', null);
  }, [cargarEstado]);

  function cambiarCategoria(nuevaCat) {
    setCategoria(nuevaCat);
    cargarEstado(nuevaCat, null);
  }

  async function manejarVoto(tipo) {
    if (!estado.actual || procesandoVoto) return;
    setProcesandoVoto(true);
    setError('');
    try {
      const nuevoEstado = await votarTrack(estado.actual.id, tipo, categoria);
      setEstado(nuevoEstado);
    } catch (err) {
      setError(err.message || 'No se pudo registrar el voto');
    } finally {
      setProcesandoVoto(false);
    }
  }

  async function manejarAgregar(payload) {
    const creado = await agregarTrack(payload);
    setCategoria('');
    await cargarEstado('', creado.id);
  }

  const actual = estado.actual;

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="brand">
          <span className="brand-dot" aria-hidden="true" />
          <div>
            <h1>Drive Music</h1>
            <p className="subtitle">Autos, música y enfoque · Recomendador propio</p>
          </div>
        </div>
        <AddTrackForm onAgregar={manejarAgregar} />
      </header>

      <CategoryFilter
        activa={categoria}
        afinidad={estado.afinidad}
        onSelect={cambiarCategoria}
      />

      {error ? <div className="alert-error">{error}</div> : null}

      <main className="main-grid">
        <section className="stage-panel">
          {cargando && !actual ? (
            <div className="player-placeholder">Cargando recomendaciones...</div>
          ) : actual ? (
            <>
              <YouTubePlayer
                youtubeId={actual.youtubeId}
                onEnded={() => manejarVoto('SKIP')}
              />

              <div className="now-playing">
                <div className="now-playing-meta">
                  <div className="badges">
                    <span className="badge">{ETIQUETA_CAT[actual.categoria] || actual.categoria}</span>
                    <span className="badge badge-muted">{actual.etiqueta}</span>
                  </div>
                  <h2>{actual.titulo}</h2>
                  <p className="channel-name">
                    {actual.canal} ·{' '}
                    <a
                      href={`https://www.youtube.com/watch?v=${actual.youtubeId}`}
                      target="_blank"
                      rel="noreferrer"
                    >
                      Abrir en YouTube
                    </a>
                  </p>
                </div>

                <div className="controls">
                  <button
                    type="button"
                    className="btn-like"
                    disabled={procesandoVoto}
                    onClick={() => manejarVoto('LIKE')}
                  >
                    Me gusta (+2 afinidad)
                  </button>
                  <button
                    type="button"
                    className="btn-skip"
                    disabled={procesandoVoto}
                    onClick={() => manejarVoto('SKIP')}
                  >
                    Siguiente
                  </button>
                  <button
                    type="button"
                    className="btn-dislike"
                    disabled={procesandoVoto}
                    onClick={() => manejarVoto('DISLIKE')}
                  >
                    No es lo mío
                  </button>
                </div>
              </div>
            </>
          ) : (
            <div className="player-placeholder">
              No quedaron videos disponibles en esta vista. Probá cambiar de categoría o agregar uno nuevo.
            </div>
          )}
        </section>

        <aside className="queue-panel">
          <div className="panel-header">
            <h3>Siguientes recomendados</h3>
            <span className="queue-count">{estado.cola.length}</span>
          </div>
          <UpNextList
            cola={estado.cola}
            onElegir={(id) => cargarEstado(categoria, id)}
          />
        </aside>
      </main>
    </div>
  );
}

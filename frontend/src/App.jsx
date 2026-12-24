import { useCallback, useEffect, useState } from 'react';
import {
  API_BASE,
  agregarTrack,
  cerrarSesion,
  descubrirVideos,
  obtenerAuthStatus,
  obtenerEstado,
  votarTrack,
} from './api/tracksApi';
import AddTrackForm from './components/AddTrackForm';
import CategoryFilter from './components/CategoryFilter';
import QueueBento from './components/QueueBento';
import TasteProfile from './components/TasteProfile';
import YouTubePlayer from './components/YouTubePlayer';

const ETIQUETA_CAT = {
  AUTOS: 'Autos',
  MUSICA: 'Música',
  AUTOSUPERACION: 'Autosuperación',
};

export default function App() {
  const [categoria, setCategoria] = useState('');
  const [estado, setEstado] = useState({
    actual: null,
    cola: [],
    favoritos: [],
    afinidad: {},
    totalCatalogo: 0,
    usaYoutubeApi: false,
  });
  const [auth, setAuth] = useState({
    autenticado: false,
    oauthHabilitado: false,
    nombre: 'Fredy (Local)',
    avatarUrl: '',
  });
  const [cargando, setCargando] = useState(true);
  const [procesandoVoto, setProcesandoVoto] = useState(false);
  const [descubriendo, setDescubriendo] = useState(false);
  const [modoCine, setModoCine] = useState(false);
  const [consulta, setConsulta] = useState('');
  const [aviso, setAviso] = useState('');
  const [error, setError] = useState('');

  const cargarInicial = useCallback(async () => {
    setCargando(true);
    setError('');
    try {
      const [estadoData, authData] = await Promise.all([
        obtenerEstado('', null),
        obtenerAuthStatus().catch(() => ({
          autenticado: false,
          oauthHabilitado: false,
          nombre: 'Fredy (Local)',
          avatarUrl: '',
        })),
      ]);
      setEstado(estadoData);
      setAuth(authData);
    } catch (err) {
      setError(err.message || 'No se pudo conectar con el backend');
    } finally {
      setCargando(false);
    }
  }, []);

  useEffect(() => {
    cargarInicial();
  }, [cargarInicial]);

  const cargarEstado = useCallback(async (cat, actualId) => {
    setError('');
    try {
      const data = await obtenerEstado(cat, actualId);
      setEstado(data);
    } catch (err) {
      setError(err.message || 'No se pudo actualizar el catálogo');
    }
  }, []);

  const manejarVoto = useCallback(
    async (tipo) => {
      if (!estado.actual || procesandoVoto) return;
      setProcesandoVoto(true);
      setError('');
      setAviso('');
      try {
        const nuevoEstado = await votarTrack(estado.actual.id, tipo, categoria);
        setEstado(nuevoEstado);
      } catch (err) {
        setError(err.message || 'No se pudo registrar el voto');
      } finally {
        setProcesandoVoto(false);
      }
    },
    [estado.actual, procesandoVoto, categoria]
  );

  // Atajos de teclado rápidos (L: Me gusta, N: Siguiente, F: Modo cine)
  useEffect(() => {
    function onKeyDown(e) {
      const tag = e.target?.tagName?.toLowerCase();
      if (tag === 'input' || tag === 'textarea' || tag === 'select') return;
      if (e.key === 'l' || e.key === 'L') manejarVoto('LIKE');
      if (e.key === 'n' || e.key === 'N') manejarVoto('SKIP');
      if (e.key === 'f' || e.key === 'F') setModoCine((v) => !v);
    }
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [manejarVoto]);

  function cambiarCategoria(nuevaCat) {
    setCategoria(nuevaCat);
    setAviso('');
    cargarEstado(nuevaCat, null);
  }

  async function manejarAgregar(payload) {
    const creado = await agregarTrack(payload);
    setCategoria('');
    setAviso(`Agregado: ${creado.titulo}`);
    await cargarEstado('', creado.id);
  }

  async function manejarDescubrir(e) {
    if (e) e.preventDefault();
    if (descubriendo) return;
    setDescubriendo(true);
    setError('');
    setAviso('');
    try {
      const res = await descubrirVideos(categoria, consulta);
      setEstado(res.estado);
      setConsulta('');
      setAviso(
        res.nuevosAgregados > 0
          ? `Se sumaron ${res.nuevosAgregados} videos nuevos desde ${res.fuente}.`
          : `Ya tenés los últimos videos de ${res.fuente}. Probá otra categoría o pegá un link.`
      );
    } catch (err) {
      setError(err.message || 'No se pudieron descubrir videos nuevos');
    } finally {
      setDescubriendo(false);
    }
  }

  async function manejarLogout() {
    await cerrarSesion();
    await cargarInicial();
  }

  const actual = estado.actual;
  const ambientThumb = actual
    ? `https://i.ytimg.com/vi/${actual.youtubeId}/hqdefault.jpg`
    : '';

  return (
    <div className="app-viewport">
      {ambientThumb ? (
        <div
          className="ambient-backdrop"
          style={{ backgroundImage: `url(${ambientThumb})` }}
          aria-hidden="true"
        />
      ) : null}

      <div className="app-shell">
        <header className="topbar">
          <div className="brand">
            <span className="brand-dot" aria-hidden="true" />
            <div>
              <h1>Drive Music</h1>
              <p className="subtitle">Autos, música y enfoque · Recomendador propio</p>
            </div>
          </div>

          <form className="discover-bar" onSubmit={manejarDescubrir}>
            {estado.usaYoutubeApi ? (
              <input
                type="search"
                className="discover-input"
                placeholder="Buscar tema en YouTube (ej. Porsche GT3, synthwave)..."
                value={consulta}
                onChange={(e) => setConsulta(e.target.value)}
              />
            ) : null}
            <button type="submit" className="btn-discover" disabled={descubriendo}>
              {descubriendo ? 'Buscando...' : 'Descubrir nuevos'}
            </button>
          </form>

          <div className="topbar-actions">
            <button
              type="button"
              className={`btn-secondary ${modoCine ? 'btn-active-outline' : ''}`}
              onClick={() => setModoCine((v) => !v)}
              title="Alternar modo enfoque (tecla F)"
            >
              {modoCine ? 'Ver paneles' : 'Modo enfoque'}
            </button>

            <AddTrackForm onAgregar={manejarAgregar} />

            {auth.autenticado ? (
              <div className="user-pill">
                {auth.avatarUrl ? (
                  <img src={auth.avatarUrl} alt="" className="user-avatar" />
                ) : null}
                <span>{auth.nombre}</span>
                <button type="button" className="btn-ghost" onClick={manejarLogout}>
                  Salir
                </button>
              </div>
            ) : auth.oauthHabilitado ? (
              <a className="btn-oauth" href={`${API_BASE}/oauth2/authorization/google`}>
                Entrar con Google
              </a>
            ) : (
              <span
                className="session-badge"
                title="Tus gustos se guardan en la base local. Cargá GOOGLE_CLIENT_ID y GOOGLE_CLIENT_SECRET para activar login con Google."
              >
                {auth.nombre}
              </span>
            )}
          </div>
        </header>

        <CategoryFilter
          activa={categoria}
          afinidad={estado.afinidad}
          onSelect={cambiarCategoria}
        />

        {aviso ? <div className="alert-info">{aviso}</div> : null}
        {error ? <div className="alert-error">{error}</div> : null}

        <main className={`main-grid ${modoCine ? 'main-grid--cinema' : ''}`}>
          <section className="bento-card stage-panel">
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
                      <span className="badge">
                        {ETIQUETA_CAT[actual.categoria] || actual.categoria}
                      </span>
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

                  <div className="controls-row">
                    <div className="controls">
                      <button
                        type="button"
                        className="btn-like"
                        disabled={procesandoVoto}
                        onClick={() => manejarVoto('LIKE')}
                      >
                        Me gusta (+2)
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
                    <span className="shortcuts-hint">
                      Atajos: <kbd>L</kbd> me gusta · <kbd>N</kbd> siguiente · <kbd>F</kbd> enfoque
                    </span>
                  </div>
                </div>
              </>
            ) : (
              <div className="player-placeholder">
                No quedaron videos disponibles en esta vista. Tocá &ldquo;Descubrir nuevos&rdquo; o cambiá de categoría.
              </div>
            )}
          </section>

          {!modoCine ? (
            <aside className="sidebar-bento">
              <TasteProfile
                afinidad={estado.afinidad}
                totalCatalogo={estado.totalCatalogo}
              />
              <QueueBento
                cola={estado.cola}
                favoritos={estado.favoritos}
                actualId={actual?.id}
                onElegir={(id) => cargarEstado(categoria, id)}
              />
            </aside>
          ) : null}
        </main>
      </div>
    </div>
  );
}

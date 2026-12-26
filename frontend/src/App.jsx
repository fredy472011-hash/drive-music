import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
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
import PlayerBar from './components/PlayerBar';
import TasteProfile from './components/TasteProfile';
import TrackGrid from './components/TrackGrid';
import YouTubePlayer from './components/YouTubePlayer';

export default function App() {
  const [vista, setVista] = useState('inicio'); // 'inicio' | 'favoritos'
  const [categoria, setCategoria] = useState('');
  const [estado, setEstado] = useState({
    actual: null,
    cola: [],
    favoritos: [],
    afinidad: {},
    artistasFavoritos: [],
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
  const [verVideo, setVerVideo] = useState(true);
  const [mostrarAgregar, setMostrarAgregar] = useState(false);
  const [verTodos, setVerTodos] = useState(false);
  const [reproduciendo, setReproduciendo] = useState(false);
  const [autoPlay, setAutoPlay] = useState(false);
  const [volumen, setVolumen] = useState(80);
  const [silenciado, setSilenciado] = useState(false);
  const [historialIds, setHistorialIds] = useState([]);
  const [progreso, setProgreso] = useState({ current: 0, duration: 0 });
  const [consulta, setConsulta] = useState('');
  const [aviso, setAviso] = useState('');
  const [error, setError] = useState('');

  const playerRef = useRef(null);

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
    async (tipo, trackIdOpcional, esFinDeCancion = false) => {
      const targetId = trackIdOpcional || estado.actual?.id;
      if (!targetId || procesandoVoto) return;
      setProcesandoVoto(true);
      setError('');
      setAviso('');
      try {
        const cambiaCancion = tipo === 'SKIP' || (tipo === 'DISLIKE' && targetId === estado.actual?.id);
        if (cambiaCancion && estado.actual?.id) {
          setAutoPlay(true);
          if (tipo === 'SKIP') {
            setHistorialIds((prev) => [...prev.slice(-19), estado.actual.id]);
          }
        }
        const nuevoEstado = await votarTrack(targetId, tipo, categoria, estado.actual?.id);
        setEstado(nuevoEstado);

        // Al terminar una canción automáticamente, suma música nueva en segundo plano si hace falta
        if (esFinDeCancion && nuevoEstado.cola.length < 25) {
          descubrirVideos(categoria, '', nuevoEstado.actual?.id)
            .then((res) => {
              if (res?.nuevosAgregados > 0 && res.estado) {
                setEstado((prev) => ({
                  ...res.estado,
                  actual: prev.actual || res.estado.actual,
                }));
              }
            })
            .catch(() => {});
        }
      } catch (err) {
        setError(err.message || 'No se pudo registrar el voto');
      } finally {
        setProcesandoVoto(false);
      }
    },
    [estado.actual, procesandoVoto, categoria]
  );

  const manejarAnterior = useCallback(() => {
    if (historialIds.length === 0) return;
    const prevId = historialIds[historialIds.length - 1];
    setHistorialIds((prev) => prev.slice(0, -1));
    setAutoPlay(true);
    cargarEstado(categoria, prevId);
  }, [historialIds, categoria, cargarEstado]);

  function cambiarCategoria(nuevaCat) {
    setVista('inicio');
    setCategoria(nuevaCat);
    setAviso('');
    cargarEstado(nuevaCat, estado.actual?.id);
  }

  async function manejarAgregar(payload) {
    const creado = await agregarTrack(payload);
    setCategoria('');
    setVista('inicio');
    setAviso(`Agregado: ${creado.titulo}`);
    const conservarActual = reproduciendo && estado.actual?.id ? estado.actual.id : creado.id;
    await cargarEstado('', conservarActual);
  }

  async function manejarDescubrir(e) {
    if (e) e.preventDefault();
    if (descubriendo) return;
    setDescubriendo(true);
    setError('');
    setAviso('');
    try {
      const res = await descubrirVideos(categoria, consulta, estado.actual?.id);
      setEstado((prev) => ({
        ...res.estado,
        actual: prev.actual || res.estado.actual,
      }));
      setConsulta('');
      setAviso(
        res.nuevosAgregados > 0
          ? `Se sumaron ${res.nuevosAgregados} temas nuevos (${res.fuente}).`
          : `Sin temas nuevos en ${res.fuente}. Probá otro filtro o cargá tu clave de YouTube API.`
      );
    } catch (err) {
      setError(err.message || 'No se pudieron descubrir temas nuevos');
    } finally {
      setDescubriendo(false);
    }
  }

  async function manejarLogout() {
    await cerrarSesion();
    await cargarInicial();
  }

  const actual = estado.actual;

  const favoritosIds = useMemo(
    () => new Set((estado.favoritos || []).map((t) => t.id)),
    [estado.favoritos]
  );

  const listaVisible = useMemo(() => {
    if (vista === 'favoritos') {
      return estado.favoritos || [];
    }
    const items = estado.cola || [];
    return verTodos ? items : items.slice(0, 12);
  }, [vista, estado.cola, estado.favoritos, verTodos]);

  const totalVistaInicio = estado.cola?.length ?? 0;

  const handleProgress = useCallback((current, duration) => {
    setProgreso({ current, duration });
  }, []);

  useEffect(() => {
    if (!actual || !('mediaSession' in navigator)) return;
    try {
      const artwork = `https://i.ytimg.com/vi/${actual.youtubeId}/hqdefault.jpg`;
      navigator.mediaSession.metadata = new window.MediaMetadata({
        title: actual.titulo,
        artist: actual.artista,
        album: 'Drive Music',
        artwork: [
          { src: artwork, sizes: '480x360', type: 'image/jpeg' },
        ],
      });
      navigator.mediaSession.setActionHandler('play', () => playerRef.current?.togglePlay());
      navigator.mediaSession.setActionHandler('pause', () => playerRef.current?.togglePlay());
      navigator.mediaSession.setActionHandler('previoustrack', () => manejarAnterior());
      navigator.mediaSession.setActionHandler('nexttrack', () => manejarVoto('SKIP'));
      navigator.mediaSession.setActionHandler('seekbackward', (details) => {
        const offset = details?.seekOffset || 10;
        playerRef.current?.seekTo(Math.max(0, progreso.current - offset));
      });
      navigator.mediaSession.setActionHandler('seekforward', (details) => {
        const offset = details?.seekOffset || 10;
        playerRef.current?.seekTo(Math.min(progreso.duration || progreso.current + offset, progreso.current + offset));
      });
      navigator.mediaSession.setActionHandler('seekto', (details) => {
        if (typeof details?.seekTime === 'number') {
          playerRef.current?.seekTo(details.seekTime);
        }
      });
    } catch {
      // Ignorar si el navegador no soporta algún handler de MediaSession
    }
  }, [actual, manejarAnterior, manejarVoto, progreso.current, progreso.duration]);

  const ambientThumb = actual
    ? `https://i.ytimg.com/vi/${actual.youtubeId}/hqdefault.jpg`
    : '';

  return (
    <div className="spotify-shell">
      <aside className="sidebar">
        <div className="sidebar-brand">
          <span className="brand-dot" aria-hidden="true" />
          <div>
            <h1>Drive Music</h1>
            <span className="brand-sub">Tu radio inteligente</span>
          </div>
        </div>

        <nav className="sidebar-nav" aria-label="Menú principal">
          <button
            type="button"
            className={`nav-btn ${vista === 'inicio' ? 'nav-btn--active' : ''}`}
            onClick={() => setVista('inicio')}
          >
            Inicio · Para vos
          </button>
          <button
            type="button"
            className={`nav-btn ${vista === 'favoritos' ? 'nav-btn--active' : ''}`}
            onClick={() => setVista('favoritos')}
          >
            <span>Me gustaron</span>
            <span className="nav-count">{estado.favoritos?.length ?? 0}</span>
          </button>
          <button
            type="button"
            className="nav-btn"
            onClick={() => setMostrarAgregar((v) => !v)}
          >
            + Agregar link de YouTube
          </button>
        </nav>

        <TasteProfile
          afinidad={estado.afinidad}
          artistasFavoritos={estado.artistasFavoritos}
        />

        {!verVideo && actual ? (
          <div className="mini-player-dock">
            <div className="mini-player-label">Video en reproducción</div>
            <YouTubePlayer
              ref={playerRef}
              youtubeId={actual.youtubeId}
              autoPlay={autoPlay}
              volumen={volumen}
              silenciado={silenciado}
              onEnded={() => manejarVoto('SKIP', null, true)}
              onPlayingChange={setReproduciendo}
              onProgress={handleProgress}
            />
          </div>
        ) : null}
      </aside>

      <main className="main-stage">
        {ambientThumb ? (
          <div
            className="ambient-glow"
            style={{ backgroundImage: `url(${ambientThumb})` }}
            aria-hidden="true"
          />
        ) : null}

        <div className="main-content">
          <header className="topbar">
            <form className="search-bar" onSubmit={manejarDescubrir}>
              <input
                type="search"
                className="search-input"
                placeholder={
                  estado.usaYoutubeApi
                    ? 'Buscar artista o tema en YouTube (ej. Kordhell, DVRST)...'
                    : 'Tocá "Descubrir para vos" para traer más temas...'
                }
                value={consulta}
                onChange={(e) => setConsulta(e.target.value)}
              />
              <button type="submit" className="btn-spotify" disabled={descubriendo}>
                {descubriendo ? 'Buscando...' : 'Descubrir para vos'}
              </button>
            </form>

            <div className="topbar-right">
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
                <span className="session-badge">{auth.nombre}</span>
              )}
            </div>
          </header>

          {mostrarAgregar ? (
            <div className="add-drawer">
              <AddTrackForm
                onAgregar={manejarAgregar}
                onCerrar={() => setMostrarAgregar(false)}
              />
            </div>
          ) : null}

          {aviso ? <div className="alert-info">{aviso}</div> : null}
          {error ? <div className="alert-error">{error}</div> : null}

          {verVideo && actual ? (
            <section className="hero-video-section">
              <div className="hero-video-box">
                <YouTubePlayer
                  ref={playerRef}
                  youtubeId={actual.youtubeId}
                  autoPlay={autoPlay}
                  volumen={volumen}
                  silenciado={silenciado}
                  puedeAnterior={historialIds.length > 0}
                  onAnterior={manejarAnterior}
                  onSiguiente={() => manejarVoto('SKIP')}
                  onEnded={() => manejarVoto('SKIP', null, true)}
                  onPlayingChange={setReproduciendo}
                  onProgress={handleProgress}
                />
              </div>
              <div className="hero-info">
                <span className="hero-kicker">SONANDO AHORA</span>
                <h2>{actual.titulo}</h2>
                <p className="hero-artist">{actual.artista}</p>
                <div className="hero-actions">
                  <button
                    type="button"
                    className="btn-spotify"
                    disabled={procesandoVoto}
                    onClick={() => manejarVoto('LIKE')}
                  >
                    ♥ Me gusta
                  </button>
                  <button
                    type="button"
                    className="btn-dark"
                    disabled={procesandoVoto}
                    onClick={() => manejarVoto('SKIP')}
                  >
                    Siguiente
                  </button>
                  <button
                    type="button"
                    className="btn-outline-danger"
                    disabled={procesandoVoto}
                    onClick={() => manejarVoto('DISLIKE')}
                  >
                    No es lo mío
                  </button>
                </div>
              </div>
            </section>
          ) : null}

          <section className="catalog-section">
            <div className="section-head">
              <h3>
                {vista === 'favoritos'
                  ? 'Tus canciones favoritas'
                  : 'Recomendado según tus gustos'}
              </h3>
              <span className="section-count">{listaVisible.length} temas</span>
            </div>

            {vista === 'inicio' ? (
              <CategoryFilter
                activa={categoria}
                afinidad={estado.afinidad}
                onSelect={cambiarCategoria}
              />
            ) : null}

            {cargando && !actual ? (
              <div className="empty-grid">Cargando tu música...</div>
            ) : (
              <>
                <TrackGrid
                  tracks={listaVisible}
                  actualId={actual?.id}
                  favoritosIds={favoritosIds}
                  onElegir={(id) => {
                    if (actual?.id && actual.id !== id) {
                      setHistorialIds((prev) => [...prev.slice(-19), actual.id]);
                    }
                    setAutoPlay(true);
                    cargarEstado(categoria, id);
                  }}
                  onLike={(id) => manejarVoto('LIKE', id)}
                />
                {vista === 'inicio' && totalVistaInicio > 12 ? (
                  <div className="grid-more-wrap">
                    <button
                      type="button"
                      className="btn-dark"
                      onClick={() => setVerTodos((v) => !v)}
                    >
                      {verTodos
                        ? 'Mostrar menos (3 filas)'
                        : `Ver los ${totalVistaInicio} temas`}
                    </button>
                  </div>
                ) : null}
              </>
            )}
          </section>
        </div>
      </main>

      <PlayerBar
        actual={actual}
        reproduciendo={reproduciendo}
        progreso={progreso}
        volumen={volumen}
        silenciado={silenciado}
        verVideo={verVideo}
        procesando={procesandoVoto}
        puedeAnterior={historialIds.length > 0}
        onTogglePlay={() => playerRef.current?.togglePlay()}
        onAnterior={manejarAnterior}
        onSeek={(seg) => playerRef.current?.seekTo(seg)}
        onVolumenChange={(v) => {
          setSilenciado(false);
          setVolumen(v);
        }}
        onToggleMute={() => setSilenciado((m) => !m)}
        onVoto={(tipo) => manejarVoto(tipo)}
        onToggleVideo={() => setVerVideo((v) => !v)}
      />
    </div>
  );
}

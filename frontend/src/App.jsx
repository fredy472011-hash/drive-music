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

function formatearTiempo(seg) {
  if (!seg || Number.isNaN(seg) || seg <= 0) return '0:00';
  const total = Math.floor(seg);
  const min = Math.floor(total / 60);
  const s = total % 60;
  return `${min}:${s < 10 ? '0' : ''}${s}`;
}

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
  const [reproductorExpandido, setReproductorExpandido] = useState(false);
  const [mostrarAgregar, setMostrarAgregar] = useState(false);
  const [verTodos, setVerTodos] = useState(false);
  const [reproduciendo, setReproduciendo] = useState(false);
  const [autoPlay, setAutoPlay] = useState(false);
  const [volumen, setVolumen] = useState(80);
  const [silenciado, setSilenciado] = useState(false);
  const [historialIds, setHistorialIds] = useState([]);
  const [progreso, setProgreso] = useState({ current: 0, duration: 0 });
  const [consulta, setConsulta] = useState('');
  const [buscadorEnfocado, setBuscadorEnfocado] = useState(false);
  const [busquedaActiva, setBusquedaActiva] = useState(null);
  const [aviso, setAviso] = useState('');
  const [error, setError] = useState('');

  const playerRef = useRef(null);
  const heroSectionRef = useRef(null);
  const searchInputRef = useRef(null);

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

  const cargarEstado = useCallback(async (cat, actualId, conservarCola = false) => {
    setError('');
    try {
      const data = await obtenerEstado(cat, actualId);
      setEstado((prev) => ({
        ...data,
        actual: actualId && prev.actual?.id === actualId ? prev.actual : data.actual,
        cola: conservarCola && prev.cola && prev.cola.length > 0 ? prev.cola : data.cola,
      }));
    } catch (err) {
      setError(err.message || 'No se pudo actualizar el catálogo');
    }
  }, []);

  const favoritosIds = useMemo(
    () => new Set((estado.favoritos || []).map((t) => t.id)),
    [estado.favoritos]
  );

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
        setEstado((prev) => ({
          ...nuevoEstado,
          actual: cambiaCancion ? nuevoEstado.actual : (prev.actual || nuevoEstado.actual),
        }));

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

  const manejarToggleLike = useCallback(
    async (trackIdOpcional) => {
      const targetId = trackIdOpcional || estado.actual?.id;
      if (!targetId) return;
      const yaEsFav = favoritosIds.has(targetId);
      const tipo = yaEsFav ? 'UNLIKE' : 'LIKE';
      setError('');

      // Cambio optimista inmediato en 0ms para que el corazón responda al instante
      setEstado((prev) => {
        const favs = prev.favoritos || [];
        if (yaEsFav) {
          return { ...prev, favoritos: favs.filter((t) => t.id !== targetId) };
        }
        if (favs.some((t) => t.id === targetId)) {
          return prev;
        }
        const candidatos = [
          prev.actual,
          ...(prev.cola || []),
          ...(busquedaActiva?.resultados || []),
        ].filter(Boolean);
        const hallado = candidatos.find((t) => t.id === targetId);
        return hallado ? { ...prev, favoritos: [hallado, ...favs] } : prev;
      });

      try {
        const nuevoEstado = await votarTrack(targetId, tipo, categoria, estado.actual?.id);
        setEstado((prev) => ({
          ...nuevoEstado,
          actual: prev.actual || nuevoEstado.actual,
          cola: prev.cola && prev.cola.length > 0 ? prev.cola : nuevoEstado.cola,
        }));
      } catch (err) {
        // Revertir si falló la petición
        setError(err.message || 'No se pudo actualizar tus Me gusta');
        cargarEstado(categoria, estado.actual?.id, true);
      }
    },
    [estado.actual, favoritosIds, busquedaActiva, categoria, cargarEstado]
  );

  const manejarAnterior = useCallback(() => {
    if (historialIds.length === 0) return;
    const prevId = historialIds[historialIds.length - 1];
    setHistorialIds((prev) => prev.slice(0, -1));
    setAutoPlay(true);
    cargarEstado(categoria, prevId, true);
  }, [historialIds, categoria, cargarEstado]);

  const abrirReproductor = useCallback(() => {
    if (!estado.actual) return;
    setVerVideo(true);
    if (window.innerWidth <= 900) {
      setReproductorExpandido(true);
    } else {
      heroSectionRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }
  }, [estado.actual]);

  const elegirCancion = useCallback(
    (id) => {
      const pool = [
        ...(busquedaActiva?.resultados || []),
        ...(estado.cola || []),
        ...(estado.favoritos || []),
      ];
      const trackElegido = pool.find((t) => t.id === id);

      if (estado.actual?.id && estado.actual.id !== id) {
        setHistorialIds((prev) => [...prev.slice(-19), estado.actual.id]);
      }
      setAutoPlay(true);
      setVerVideo(true);

      if (trackElegido) {
        setEstado((prev) => ({ ...prev, actual: trackElegido }));
      }

      if (window.innerWidth <= 900) {
        setReproductorExpandido(true);
      } else {
        heroSectionRef.current?.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
      }

      cargarEstado(categoria, id, true);
    },
    [busquedaActiva, estado.cola, estado.favoritos, estado.actual, categoria, cargarEstado]
  );

  function cambiarCategoria(nuevaCat) {
    setVista('inicio');
    setBusquedaActiva(null);
    setCategoria(nuevaCat);
    setAviso('');
    cargarEstado(nuevaCat, estado.actual?.id);
  }

  async function manejarAgregar(payload) {
    const creado = await agregarTrack(payload);
    setCategoria('');
    setBusquedaActiva(null);
    setVista('inicio');
    setAviso(`Agregado: ${creado.titulo}`);
    const conservarActual = reproduciendo && estado.actual?.id ? estado.actual.id : creado.id;
    await cargarEstado('', conservarActual);
  }

  async function manejarBuscar(e) {
    if (e) e.preventDefault();
    const termino = consulta.trim();
    if (!termino) {
      if (busquedaActiva) setBusquedaActiva(null);
      return;
    }
    if (descubriendo) return;
    setDescubriendo(true);
    setError('');
    setAviso('');
    setVista('inicio');
    try {
      const res = await descubrirVideos(categoria, termino, estado.actual?.id);
      setEstado((prev) => ({
        ...res.estado,
        actual: prev.actual || res.estado.actual,
      }));
      const resultados = res.resultadosBusqueda || [];
      setBusquedaActiva({ termino, resultados });
      setAviso(
        resultados.length > 0
          ? `Mostrando ${resultados.length} resultados para "${termino}" (${res.fuente}).`
          : `Sin resultados para "${termino}".`
      );
    } catch (err) {
      setError(err.message || 'No se pudo completar la búsqueda');
    } finally {
      setDescubriendo(false);
    }
  }

  async function manejarDescubrir() {
    if (descubriendo) return;
    setDescubriendo(true);
    setError('');
    setAviso('');
    setBusquedaActiva(null);
    try {
      const res = await descubrirVideos(categoria, '', estado.actual?.id);
      setEstado((prev) => ({
        ...res.estado,
        actual: prev.actual || res.estado.actual,
      }));
      setAviso(
        res.nuevosAgregados > 0
          ? `Se sumaron ${res.nuevosAgregados} temas nuevos (${res.fuente}).`
          : `Catálogo al día (${res.fuente}). Probá buscar un artista o filtro distinto.`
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
  const esActualFav = actual ? favoritosIds.has(actual.id) : false;
  const mostrarBotonBuscar = buscadorEnfocado || consulta.trim().length > 0;

  const listaVisible = useMemo(() => {
    if (vista === 'favoritos') {
      return estado.favoritos || [];
    }
    if (busquedaActiva) {
      return busquedaActiva.resultados || [];
    }
    const items = estado.cola || [];
    return verTodos ? items : items.slice(0, 12);
  }, [vista, busquedaActiva, estado.cola, estado.favoritos, verTodos]);

  const totalVistaInicio = estado.cola?.length ?? 0;
  const duracionMax = progreso.duration > 0 ? Math.floor(progreso.duration) : 0;
  const pctHero = duracionMax > 0 ? Math.min(100, Math.max(0, ((progreso.current || 0) / duracionMax) * 100)) : 0;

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
    <div className={`spotify-shell ${reproductorExpandido ? 'spotify-shell--player-expanded' : ''}`}>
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
            className={`nav-btn ${vista === 'inicio' && !busquedaActiva ? 'nav-btn--active' : ''}`}
            onClick={() => {
              setVista('inicio');
              setBusquedaActiva(null);
            }}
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

        <div className="sidebar-favs" aria-label="Tus canciones favoritas">
          <div className="sidebar-favs-head">
            <span className="sidebar-section-title">Tus Me gusta</span>
            {estado.favoritos?.length > 0 ? (
              <button
                type="button"
                className="sidebar-favs-more"
                onClick={() => setVista('favoritos')}
              >
                Ver todo
              </button>
            ) : null}
          </div>

          {!estado.favoritos || estado.favoritos.length === 0 ? (
            <p className="sidebar-favs-empty">Tus canciones con ♥ aparecerán acá.</p>
          ) : (
            <div className="sidebar-favs-list">
              {estado.favoritos.map((fav) => {
                const esFavActual = fav.id === actual?.id;
                return (
                  <div
                    key={fav.id}
                    className={`sidebar-fav-item ${esFavActual ? 'sidebar-fav-item--active' : ''}`}
                  >
                    <button
                      type="button"
                      className="sidebar-fav-play"
                      onClick={() => elegirCancion(fav.id)}
                      title={`Reproducir ${fav.titulo}`}
                    >
                      <img
                        src={`https://i.ytimg.com/vi/${fav.youtubeId}/mqdefault.jpg`}
                        alt=""
                        className="sidebar-fav-thumb"
                        loading="lazy"
                      />
                      <span className="sidebar-fav-meta">
                        <span className="sidebar-fav-title">{fav.titulo}</span>
                        <span className="sidebar-fav-artist">{fav.artista}</span>
                      </span>
                    </button>
                    <button
                      type="button"
                      className="icon-heart icon-heart--active sidebar-fav-heart"
                      onClick={() => manejarToggleLike(fav.id)}
                      title="Quitar de tus Me gusta"
                      aria-label={`Quitar ${fav.titulo} de tus Me gusta`}
                    >
                      ♥
                    </button>
                  </div>
                );
              })}
            </div>
          )}
        </div>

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
            <form className="search-bar" onSubmit={manejarBuscar}>
              <input
                ref={searchInputRef}
                type="search"
                className="search-input"
                placeholder="Buscar artista o canción (ej. Michael Jackson, Starboy)..."
                value={consulta}
                onFocus={() => setBuscadorEnfocado(true)}
                onBlur={() => setBuscadorEnfocado(false)}
                onChange={(e) => setConsulta(e.target.value)}
              />
              {consulta ? (
                <button
                  type="button"
                  className="btn-clear-input"
                  aria-label="Limpiar búsqueda"
                  onMouseDown={(e) => e.preventDefault()}
                  onClick={() => {
                    setConsulta('');
                    setBusquedaActiva(null);
                    setAviso('');
                    setBuscadorEnfocado(false);
                    searchInputRef.current?.blur();
                  }}
                >
                  ✕
                </button>
              ) : null}
              {mostrarBotonBuscar ? (
                <button
                  type="submit"
                  className="btn-spotify"
                  disabled={descubriendo}
                  onMouseDown={(e) => e.preventDefault()}
                >
                  {descubriendo ? 'Buscando...' : 'Buscar'}
                </button>
              ) : (
                <button
                  type="button"
                  className="btn-spotify"
                  disabled={descubriendo}
                  onClick={manejarDescubrir}
                >
                  {descubriendo ? 'Cargando...' : 'Descubrir para vos'}
                </button>
              )}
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
            <section
              ref={heroSectionRef}
              className={`hero-video-section ${reproductorExpandido ? 'hero-video-section--expanded' : ''}`}
            >
              <div className="hero-expanded-header">
                <span className="hero-expanded-kicker">REPRODUCIENDO AHORA</span>
                <button
                  type="button"
                  className="btn-minimize-player"
                  onClick={() => setReproductorExpandido(false)}
                >
                  ⌄ Minimizar reproductor
                </button>
              </div>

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

                <div className="hero-expanded-controls">
                  <div className="pb-progress-row">
                    <span className="pb-time">{formatearTiempo(progreso.current)}</span>
                    <input
                      type="range"
                      className="pb-seek-slider"
                      min={0}
                      max={duracionMax > 0 ? duracionMax : 100}
                      step={1}
                      value={Math.min(Math.floor(progreso.current || 0), duracionMax > 0 ? duracionMax : 100)}
                      disabled={duracionMax <= 0}
                      style={{ '--seek-pct': `${pctHero}%` }}
                      onChange={(e) => playerRef.current?.seekTo(Number(e.target.value))}
                      aria-label="Adelantar o retroceder canción"
                    />
                    <span className="pb-time pb-time-total">{formatearTiempo(duracionMax)}</span>
                  </div>
                  <div className="hero-expanded-btns">
                    <button
                      type="button"
                      className="pb-icon-btn"
                      disabled={historialIds.length === 0 || procesandoVoto}
                      onClick={manejarAnterior}
                      aria-label="Canción anterior"
                    >
                      ⏮
                    </button>
                    <button
                      type="button"
                      className="pb-seek-step"
                      disabled={duracionMax <= 0}
                      onClick={() => playerRef.current?.seekTo(Math.max(0, (progreso.current || 0) - 10))}
                    >
                      -10s
                    </button>
                    <button
                      type="button"
                      className="hero-play-big"
                      onClick={() => playerRef.current?.togglePlay()}
                      aria-label={reproduciendo ? 'Pausar' : 'Reproducir'}
                    >
                      {reproduciendo ? '❚❚' : '▶'}
                    </button>
                    <button
                      type="button"
                      className="pb-seek-step"
                      disabled={duracionMax <= 0}
                      onClick={() => playerRef.current?.seekTo(Math.min(duracionMax, (progreso.current || 0) + 10))}
                    >
                      +10s
                    </button>
                    <button
                      type="button"
                      className="pb-icon-btn"
                      disabled={procesandoVoto}
                      onClick={() => manejarVoto('SKIP')}
                      aria-label="Siguiente recomendada"
                    >
                      ⏭
                    </button>
                  </div>
                </div>

                <div className="hero-actions">
                  <button
                    type="button"
                    className={`btn-like ${esActualFav ? 'btn-like--active' : ''}`}
                    aria-pressed={esActualFav}
                    title={esActualFav ? 'Quitar de tus Me gusta' : 'Agregar a tus Me gusta'}
                    onClick={() => manejarToggleLike(actual.id)}
                  >
                    {esActualFav ? '♥ En tus Me gusta' : '♥ Me gusta'}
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

          {vista === 'inicio' && !busquedaActiva && estado.favoritos?.length > 0 ? (
            <section className="mobile-favs-section" aria-label="Tus Me gusta">
              <div className="mobile-favs-head">
                <span className="mobile-favs-title">♥ Tus Me gusta</span>
                <button
                  type="button"
                  className="sidebar-favs-more"
                  onClick={() => setVista('favoritos')}
                >
                  Ver todos ({estado.favoritos.length})
                </button>
              </div>
              <div className="mobile-favs-strip">
                {estado.favoritos.map((fav) => (
                  <button
                    key={fav.id}
                    type="button"
                    className={`mobile-fav-pill ${fav.id === actual?.id ? 'mobile-fav-pill--active' : ''}`}
                    onClick={() => elegirCancion(fav.id)}
                  >
                    <img
                      src={`https://i.ytimg.com/vi/${fav.youtubeId}/mqdefault.jpg`}
                      alt=""
                      className="mobile-fav-thumb"
                      loading="lazy"
                    />
                    <span className="sidebar-fav-meta">
                      <span className="sidebar-fav-title">{fav.titulo}</span>
                      <span className="sidebar-fav-artist">{fav.artista}</span>
                    </span>
                  </button>
                ))}
              </div>
            </section>
          ) : null}

          <section className="catalog-section">
            <div className="section-head">
              <h3>
                {vista === 'favoritos'
                  ? 'Tus canciones favoritas'
                  : busquedaActiva
                    ? `Resultados para "${busquedaActiva.termino}"`
                    : 'Recomendado según tus gustos'}
              </h3>
              <div className="section-head-right">
                {vista === 'inicio' && busquedaActiva ? (
                  <button
                    type="button"
                    className="btn-clear-search"
                    onClick={() => {
                      setBusquedaActiva(null);
                      setConsulta('');
                      setAviso('');
                      setBuscadorEnfocado(false);
                    }}
                  >
                    ← Volver a recomendaciones
                  </button>
                ) : null}
                <span className="section-count">{listaVisible.length} temas</span>
              </div>
            </div>

            {vista === 'inicio' && !busquedaActiva ? (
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
                  onElegir={elegirCancion}
                  onLike={(id) => manejarToggleLike(id)}
                />
                {vista === 'inicio' && !busquedaActiva && totalVistaInicio > 12 ? (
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
        esFavorito={esActualFav}
        reproduciendo={reproduciendo}
        progreso={progreso}
        volumen={volumen}
        silenciado={silenciado}
        verVideo={verVideo}
        procesando={procesandoVoto}
        puedeAnterior={historialIds.length > 0}
        onAbrirReproductor={abrirReproductor}
        onTogglePlay={() => playerRef.current?.togglePlay()}
        onAnterior={manejarAnterior}
        onSeek={(seg) => playerRef.current?.seekTo(seg)}
        onVolumenChange={(v) => {
          setSilenciado(false);
          setVolumen(v);
        }}
        onToggleMute={() => setSilenciado((m) => !m)}
        onToggleLike={() => manejarToggleLike(actual?.id)}
        onVoto={(tipo) => manejarVoto(tipo)}
        onToggleVideo={() => setVerVideo((v) => !v)}
      />
    </div>
  );
}

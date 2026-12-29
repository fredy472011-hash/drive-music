import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  API_BASE,
  agregarTrack,
  cerrarSesion,
  descubrirVideos,
  obtenerAuthStatus,
  obtenerEstado,
  obtenerTokenAuth,
  registrarEscucha,
  sincronizarLikesYoutube,
  votarTrack,
} from './api/tracksApi';
import AddTrackForm from './components/AddTrackForm';
import BrandLogo from './components/BrandLogo';
import CategoryFilter from './components/CategoryFilter';
import LoginView from './components/LoginView';
import PlayerBar from './components/PlayerBar';
import TasteProfile from './components/TasteProfile';
import TopListenedView from './components/TopListenedView';
import TrackGrid from './components/TrackGrid';
import YouTubePlayer from './components/YouTubePlayer';

const MODOS_SINTONIA = [
  { id: '', label: '✦ Para vos', title: 'Equilibrio entre tus artistas favoritos y descubrimientos afines' },
  { id: 'CONOCIDAS', label: '★ Mis artistas', title: 'Priorizar otras canciones de los artistas que ya te gustan o más escuchás' },
  { id: 'DESCUBRIR', label: '🧭 Descubrir', title: 'Priorizar artistas nuevos con el mismo sonido de lo que estás escuchando' },
];

const MODOS_ANIMO = [
  {
    id: 'ruta',
    label: 'Modo Ruta',
    categorias: ['DRIFT_PHONK', 'SYNTH_PHONK', 'PHONK_HOUSE'],
  },
  {
    id: 'enfoque',
    label: 'Enfoque & Código',
    categorias: ['SYNTH_PHONK', 'POP'],
  },
  {
    id: 'energia',
    label: 'Energía & Gym',
    categorias: ['PHONK_HOUSE', 'DARK_PHONK', 'DRIFT_PHONK', 'MIX_URBANO'],
  },
  {
    id: 'chill',
    label: 'Chill & Urbano',
    categorias: ['POP', 'MIX_URBANO', 'SYNTH_PHONK'],
  },
];

const ESTADO_VACIO = {
  actual: null,
  cola: [],
  favoritos: [],
  afinidad: {},
  artistasFavoritos: [],
  totalCatalogo: 0,
  usaYoutubeApi: false,
  usaGeminiIa: false,
  minutosEscuchadosTotales: 0,
  topEscuchadas: [],
};

function claveCacheUsuario(usuarioId) {
  return usuarioId ? `drivemusic_estado_v2_${usuarioId}` : null;
}

function leerEstadoCache(usuarioId) {
  const key = claveCacheUsuario(usuarioId);
  if (!key) return null;
  try {
    const raw = window.localStorage.getItem(key);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    if (parsed && parsed.actual && Array.isArray(parsed.cola)) {
      return { ...ESTADO_VACIO, ...parsed };
    }
  } catch {
    // Ignorar si localStorage no está disponible o el JSON expiró
  }
  return null;
}

function formatearTiempo(seg) {
  if (!seg || Number.isNaN(seg) || seg <= 0) return '0:00';
  const total = Math.floor(seg);
  const min = Math.floor(total / 60);
  const s = total % 60;
  return `${min}:${s < 10 ? '0' : ''}${s}`;
}

function mezclarMetadataSinPisarActual(prev, data) {
  return {
    ...prev,
    favoritos: data.favoritos,
    afinidad: data.afinidad,
    artistasFavoritos: data.artistasFavoritos,
    totalCatalogo: data.totalCatalogo,
    usaYoutubeApi: data.usaYoutubeApi,
    usaGeminiIa: data.usaGeminiIa,
    minutosEscuchadosTotales: data.minutosEscuchadosTotales,
    topEscuchadas: data.topEscuchadas,
  };
}

function necesitaRecargaRecomendaciones(cola, actualTrackOId, catObjetivo, usaGeminiIa) {
  const esObjeto = Boolean(actualTrackOId && typeof actualTrackOId === 'object');
  const actualId = esObjeto ? actualTrackOId.id : actualTrackOId;
  const delEstilo = (cola || []).filter(
    (t) => t.id !== actualId && (!catObjetivo || t.categoria === catObjetivo)
  );
  if (delEstilo.length < 10) return true;

  const actualTrack = esObjeto
    ? actualTrackOId
    : (cola || []).find((t) => t.id === actualId);
  const artistaActualLower = actualTrack?.artista?.trim().toLowerCase() || '';

  const top12 = delEstilo.slice(0, 12);
  const curadosEnTop12 = top12.filter((t) => {
    const etq = (t.etiqueta || '').toLowerCase();
    return etq.startsWith('gemini ia') || etq.startsWith('youtube mix');
  }).length;
  if (curadosEnTop12 < 5) return true;

  if (artistaActualLower) {
    const conectados = top12.filter((t) => {
      const etq = (t.etiqueta || '').toLowerCase();
      const art = (t.artista || '').toLowerCase();
      return etq.includes(artistaActualLower) || art.includes(artistaActualLower);
    }).length;
    if (conectados < 2) return true;
  }

  return false;
}

export default function App() {
  const [vista, setVista] = useState('inicio'); // 'inicio' | 'favoritos' | 'escuchadas'
  const [categoria, setCategoria] = useState('');
  const [categoriaFav, setCategoriaFav] = useState('');
  const [modoAnimo, setModoAnimo] = useState('');
  const [sintonia, setSintonia] = useState('');
  const [soloFavoritos, setSoloFavoritos] = useState(false);
  const [estado, setEstado] = useState(ESTADO_VACIO);
  const [auth, setAuth] = useState({
    autenticado: false,
    oauthHabilitado: false,
    usuarioId: '',
    nombre: '',
    avatarUrl: '',
  });
  const [verificandoSesion, setVerificandoSesion] = useState(true);
  const [mensajeAuth, setMensajeAuth] = useState('');
  const [cargando, setCargando] = useState(true);
  const [procesandoVoto, setProcesandoVoto] = useState(false);
  const [descubriendo, setDescubriendo] = useState(false);
  const [verVideo, setVerVideo] = useState(true);
  const [reproductorExpandido, setReproductorExpandido] = useState(false);
  const [mostrarAgregar, setMostrarAgregar] = useState(false);
  const [verTodos, setVerTodos] = useState(false);
  const [reproduciendo, setReproduciendo] = useState(false);
  const [buffering, setBuffering] = useState(false);
  const [autoPlay, setAutoPlay] = useState(false);
  const [volumen, setVolumen] = useState(80);
  const [silenciado, setSilenciado] = useState(false);
  const [historialIds, setHistorialIds] = useState([]);
  const [progreso, setProgreso] = useState({ current: 0, duration: 0 });
  const [offsetSiguiente, setOffsetSiguiente] = useState(0);
  const [temasSesion, setTemasSesion] = useState(1);
  const [consulta, setConsulta] = useState('');
  const [buscadorEnfocado, setBuscadorEnfocado] = useState(false);
  const [busquedaActiva, setBusquedaActiva] = useState(null);
  const [aviso, setAviso] = useState('');
  const [error, setError] = useState('');

  const playerRef = useRef(null);
  const heroSectionRef = useRef(null);
  const catalogSectionRef = useRef(null);
  const searchInputRef = useRef(null);
  const likesEnVueloRef = useRef(new Set());
  const ultimoContadoRef = useRef(null);
  const estadoActualRef = useRef(estado.actual);
  const erroresSeguidosRef = useRef(0);
  const ultimoAutoSkipTsRef = useRef(0);
  const autoDescubriendoRef = useRef(false);
  const ultimoAutoDescubrirTsRef = useRef(0);
  const escuchaAccRef = useRef({ trackId: null, segundos: 0 });
  const seleccionSeqRef = useRef(0);
  const sintoniaRef = useRef('');

  useEffect(() => {
    sintoniaRef.current = sintonia;
  }, [sintonia]);

  useEffect(() => {
    estadoActualRef.current = estado.actual;
  }, [estado.actual]);

  useEffect(() => {
    if (!auth.autenticado) return;
    const key = claveCacheUsuario(auth.usuarioId);
    if (!key) return;
    if (!estado?.actual || !Array.isArray(estado?.cola) || estado.cola.length === 0) return;
    try {
      window.localStorage.setItem(
        key,
        JSON.stringify({
          actual: estado.actual,
          cola: estado.cola.slice(0, 24),
          favoritos: (estado.favoritos || []).slice(0, 40),
          afinidad: estado.afinidad || {},
          artistasFavoritos: estado.artistasFavoritos || [],
          totalCatalogo: estado.totalCatalogo || 0,
          usaYoutubeApi: Boolean(estado.usaYoutubeApi),
          usaGeminiIa: Boolean(estado.usaGeminiIa),
          minutosEscuchadosTotales: estado.minutosEscuchadosTotales || 0,
          topEscuchadas: estado.topEscuchadas || [],
        })
      );
    } catch {
      // Ignorar cuota de localStorage
    }
  }, [estado, auth.autenticado, auth.usuarioId]);

  useEffect(() => {
    if (!aviso) return undefined;
    const t = setTimeout(() => setAviso(''), 4500);
    return () => clearTimeout(t);
  }, [aviso]);

  const cargarDatosUsuarioAutenticado = useCallback(async (idPrevioInicial = null) => {
    const seq = seleccionSeqRef.current;
    setCargando(true);
    setError('');
    try {
      const idPrevio = idPrevioInicial ?? estadoActualRef.current?.id ?? null;
      const sintoniaActiva = sintoniaRef.current;
      const estadoData = await obtenerEstado('', idPrevio, sintoniaActiva);
      setEstado((prev) => {
        if (seleccionSeqRef.current !== seq) {
          return mezclarMetadataSinPisarActual(prev, estadoData);
        }
        return {
          ...estadoData,
          actual: idPrevio && prev.actual?.id === idPrevio ? prev.actual : estadoData.actual,
        };
      });
      if (
        seleccionSeqRef.current === seq &&
        estadoData?.actual?.id &&
        !ultimoContadoRef.current
      ) {
        ultimoContadoRef.current = estadoData.actual.id;
      }

      const idActivo = idPrevio || estadoData?.actual?.id;
      const trackActivo =
        (estadoActualRef.current?.id === idActivo ? estadoActualRef.current : null) ||
        estadoData?.actual ||
        idActivo;
      const catActiva = estadoActualRef.current?.categoria || estadoData?.actual?.categoria;
      if (
        seleccionSeqRef.current === seq &&
        idActivo &&
        !autoDescubriendoRef.current &&
        necesitaRecargaRecomendaciones(
          estadoData?.cola,
          trackActivo,
          catActiva,
          Boolean(estadoData?.usaGeminiIa)
        )
      ) {
        autoDescubriendoRef.current = true;
        ultimoAutoDescubrirTsRef.current = Date.now();
        descubrirVideos('', '', idActivo, '', sintoniaRef.current)
          .then((res) => {
            if (res?.nuevosAgregados > 0 && res.estado) {
              setEstado((prev) => {
                if (seleccionSeqRef.current !== seq) {
                  return mezclarMetadataSinPisarActual(prev, res.estado);
                }
                return {
                  ...res.estado,
                  actual: prev.actual || res.estado.actual,
                };
              });
            }
          })
          .catch(() => {})
          .finally(() => {
            autoDescubriendoRef.current = false;
          });
      }
    } catch (err) {
      if (!estadoActualRef.current) {
        setError(err.message || 'No se pudo conectar con el backend');
      }
    } finally {
      setCargando(false);
    }
  }, []);

  const cargarInicial = useCallback(async () => {
    setVerificandoSesion(true);
    const tieneToken = Boolean(obtenerTokenAuth());
    try {
      const authData = await obtenerAuthStatus();
      if (authData?.autenticado) {
        setAuth(authData);
        const cache = leerEstadoCache(authData.usuarioId);
        if (cache) {
          setEstado(cache);
          estadoActualRef.current = cache.actual;
        }
        setVerificandoSesion(false);
        await cargarDatosUsuarioAutenticado(cache?.actual?.id || null);
      } else {
        setAuth({
          autenticado: false,
          oauthHabilitado: Boolean(authData?.oauthHabilitado),
          usuarioId: '',
          nombre: '',
          avatarUrl: '',
        });
        setCargando(false);
        setVerificandoSesion(false);
      }
    } catch {
      if (tieneToken) {
        setMensajeAuth('');
      }
      setAuth({
        autenticado: false,
        oauthHabilitado: false,
        usuarioId: '',
        nombre: '',
        avatarUrl: '',
      });
      setCargando(false);
      setVerificandoSesion(false);
    }
  }, [cargarDatosUsuarioAutenticado]);

  useEffect(() => {
    cargarInicial();
  }, [cargarInicial]);

  useEffect(() => {
    const id = estado.actual?.id;
    if (id && ultimoContadoRef.current && ultimoContadoRef.current !== id) {
      ultimoContadoRef.current = id;
      setTemasSesion((n) => n + 1);
      setOffsetSiguiente(0);
    } else if (id && !ultimoContadoRef.current) {
      ultimoContadoRef.current = id;
    }
  }, [estado.actual?.id]);

  const aplicarEscuchaEnEstado = useCallback((dto) => {
    if (!dto || !dto.id) return;
    setEstado((prev) => {
      const actuales = Array.isArray(prev.topEscuchadas) ? prev.topEscuchadas : [];
      const existe = actuales.some((t) => t.id === dto.id);
      const mezcladas = existe
        ? actuales.map((t) => (t.id === dto.id ? { ...t, ...dto } : t))
        : [...actuales, dto];
      const ordenadas = [...mezcladas]
        .sort((a, b) => (b.segundosEscuchados || 0) - (a.segundosEscuchados || 0))
        .slice(0, 12);
      const sumaSegundos = ordenadas.reduce(
        (acc, t) => acc + Math.max(0, t.segundosEscuchados || 0),
        0
      );
      return {
        ...prev,
        topEscuchadas: ordenadas,
        minutosEscuchadosTotales: Math.max(
          prev.minutosEscuchadosTotales || 0,
          Math.floor(sumaSegundos / 60)
        ),
      };
    });
  }, []);

  const enviarEscuchaPendiente = useCallback((completa = false, trackIdForzado = null) => {
    const acc = escuchaAccRef.current;
    const targetId = trackIdForzado || acc.trackId;
    if (!targetId) return;

    const mismoTrack = acc.trackId === targetId;
    const enteros = mismoTrack ? Math.floor(acc.segundos) : 0;

    if (enteros < 1) {
      if (completa && mismoTrack) {
        acc.segundos = 0;
        registrarEscucha(targetId, 1, true)
          .then((dto) => {
            if (dto) aplicarEscuchaEnEstado(dto);
          })
          .catch(() => {});
      }
      return;
    }

    if (completa) {
      acc.segundos = 0;
    } else {
      acc.segundos = Math.max(0, acc.segundos - enteros);
    }

    registrarEscucha(targetId, Math.min(120, enteros), completa)
      .then((dto) => {
        if (dto) aplicarEscuchaEnEstado(dto);
      })
      .catch(() => {});
  }, [aplicarEscuchaEnEstado]);

  const actualTrackId = estado.actual?.id;
  useEffect(() => {
    if (!reproduciendo || buffering || !actualTrackId) return undefined;

    if (escuchaAccRef.current.trackId && escuchaAccRef.current.trackId !== actualTrackId) {
      enviarEscuchaPendiente(false);
      escuchaAccRef.current = { trackId: actualTrackId, segundos: 0 };
    } else if (!escuchaAccRef.current.trackId) {
      escuchaAccRef.current = { trackId: actualTrackId, segundos: 0 };
    }

    let ultimoTs = Date.now();
    const intervalId = window.setInterval(() => {
      const ahora = Date.now();
      const deltaSeg = Math.min(2.5, Math.max(0, (ahora - ultimoTs) / 1000));
      ultimoTs = ahora;
      escuchaAccRef.current.segundos += deltaSeg;
      if (escuchaAccRef.current.segundos >= 15) {
        enviarEscuchaPendiente(false);
      }
    }, 1000);

    return () => {
      window.clearInterval(intervalId);
      enviarEscuchaPendiente(false);
    };
  }, [reproduciendo, buffering, actualTrackId, enviarEscuchaPendiente]);

  useEffect(() => {
    function manejarOcultamiento() {
      if (document.visibilityState === 'hidden') {
        enviarEscuchaPendiente(false);
      }
    }
    function manejarSalida() {
      enviarEscuchaPendiente(false);
    }

    document.addEventListener('visibilitychange', manejarOcultamiento);
    window.addEventListener('beforeunload', manejarSalida);
    return () => {
      document.removeEventListener('visibilitychange', manejarOcultamiento);
      window.removeEventListener('beforeunload', manejarSalida);
    };
  }, [enviarEscuchaPendiente]);

  const cargarEstado = useCallback(
    async (cat, actualId, conservarCola = false, seqEsperado = null, sintoniaOverride = null) => {
      const seq = seqEsperado ?? seleccionSeqRef.current;
      const sintoniaActiva = sintoniaOverride ?? sintoniaRef.current;
      setError('');
      try {
        const data = await obtenerEstado(cat, actualId, sintoniaActiva);
      setEstado((prev) => {
        if (seleccionSeqRef.current !== seq) {
          return mezclarMetadataSinPisarActual(prev, data);
        }
        return {
          ...data,
          actual: actualId && prev.actual?.id === actualId ? prev.actual : data.actual,
          cola: conservarCola && prev.cola && prev.cola.length > 0 ? prev.cola : data.cola,
        };
      });
      return data;
    } catch (err) {
      setError(err.message || 'No se pudo actualizar el catálogo');
      return null;
    }
  }, []);

  const favoritosIds = useMemo(
    () => new Set((estado.favoritos || []).map((t) => t.id)),
    [estado.favoritos]
  );

  const colaFiltradaInicio = useMemo(() => {
    const base = (estado.cola || []).filter((t) => t.id !== estado.actual?.id);
    if (!modoAnimo) return base;
    const modo = MODOS_ANIMO.find((m) => m.id === modoAnimo);
    if (!modo) return base;
    const preferidas = new Set(modo.categorias);
    const coinciden = base.filter((t) => preferidas.has(t.categoria));
    const resto = base.filter((t) => !preferidas.has(t.categoria));
    return coinciden.length >= 4 ? coinciden : [...coinciden, ...resto];
  }, [estado.cola, estado.actual?.id, modoAnimo]);

  const favoritosFiltrados = useMemo(() => {
    const favs = estado.favoritos || [];
    return categoriaFav ? favs.filter((t) => t.categoria === categoriaFav) : favs;
  }, [estado.favoritos, categoriaFav]);

  const candidatosSiguientes = useMemo(() => {
    if (soloFavoritos && favoritosFiltrados.length > 1) {
      return favoritosFiltrados.filter((t) => t.id !== estado.actual?.id);
    }
    const filtrados = colaFiltradaInicio.filter(
      (t) => t.id !== estado.actual?.id && !favoritosIds.has(t.id)
    );
    if (filtrados.length > 0) return filtrados;
    return (estado.cola || []).filter((t) => t.id !== estado.actual?.id);
  }, [
    soloFavoritos,
    favoritosFiltrados,
    colaFiltradaInicio,
    estado.cola,
    estado.actual?.id,
    favoritosIds,
  ]);

  const siguienteTrack = useMemo(() => {
    if (candidatosSiguientes.length === 0) return null;
    return candidatosSiguientes[offsetSiguiente % candidatosSiguientes.length];
  }, [candidatosSiguientes, offsetSiguiente]);

  const manejarFinDeCancion = useCallback(() => {
    enviarEscuchaPendiente(true, estado.actual?.id);
    if (!siguienteTrack) return;

    seleccionSeqRef.current += 1;
    const miSeq = seleccionSeqRef.current;

    if (estado.actual?.id) {
      setHistorialIds((prev) => [...prev.slice(-19), estado.actual.id]);
    }
    setAutoPlay(true);
    setOffsetSiguiente(0);
    setProgreso({ current: 0, duration: 0 });
    setEstado((prev) => ({ ...prev, actual: siguienteTrack }));
    if (siguienteTrack.youtubeId) {
      playerRef.current?.playVideo(siguienteTrack.youtubeId);
    }

    if (!soloFavoritos) {
      cargarEstado(categoria, siguienteTrack.id, false, miSeq).then((data) => {
        if (!data || seleccionSeqRef.current !== miSeq) return;
        const catRef = categoria || siguienteTrack.categoria || data.actual?.categoria;
        const ahoraMs = Date.now();
        if (
          !autoDescubriendoRef.current &&
          ahoraMs - ultimoAutoDescubrirTsRef.current >= 22000 &&
          necesitaRecargaRecomendaciones(
            data.cola,
            siguienteTrack,
            catRef,
            Boolean(data.usaGeminiIa)
          )
        ) {
          autoDescubriendoRef.current = true;
          ultimoAutoDescubrirTsRef.current = ahoraMs;
          descubrirVideos(categoria, '', siguienteTrack.id, '', sintoniaRef.current)
            .then((res) => {
              if (res?.nuevosAgregados > 0 && res.estado) {
                setEstado((prev) => {
                  if (seleccionSeqRef.current !== miSeq) {
                    return mezclarMetadataSinPisarActual(prev, res.estado);
                  }
                  return {
                    ...res.estado,
                    actual: prev.actual || res.estado.actual,
                  };
                });
              }
            })
            .catch(() => {})
            .finally(() => {
              autoDescubriendoRef.current = false;
            });
        }
      });
    }
  }, [
    enviarEscuchaPendiente,
    estado.actual?.id,
    siguienteTrack,
    soloFavoritos,
    categoria,
    cargarEstado,
  ]);

  const manejarVoto = useCallback(
    async (tipo, trackIdOpcional, esFinDeCancion = false) => {
      if (tipo === 'SKIP' && soloFavoritos && siguienteTrack) {
        seleccionSeqRef.current += 1;
        setAutoPlay(true);
        setOffsetSiguiente(0);
        setProgreso({ current: 0, duration: 0 });
        if (estado.actual?.id) {
          setHistorialIds((prev) => [...prev.slice(-19), estado.actual.id]);
        }
        setEstado((prev) => ({ ...prev, actual: siguienteTrack }));
        if (siguienteTrack.youtubeId) {
          playerRef.current?.playVideo(siguienteTrack.youtubeId);
        }
        return;
      }

      const targetId = trackIdOpcional || estado.actual?.id;
      if (!targetId || procesandoVoto) return;
      setProcesandoVoto(true);
      setError('');
      setAviso('');
      try {
        const cambiaCancion = tipo === 'SKIP' || (tipo === 'DISLIKE' && targetId === estado.actual?.id);
        let miSeq = seleccionSeqRef.current;
        if (cambiaCancion) {
          seleccionSeqRef.current += 1;
          miSeq = seleccionSeqRef.current;
        }

        let proximoElegido = null;
        if (cambiaCancion) {
          if (tipo === 'DISLIKE') {
            const artistaActualLower = estado.actual?.artista?.trim().toLowerCase();
            proximoElegido =
              candidatosSiguientes.find(
                (t) =>
                  t.id !== targetId &&
                  t.artista?.trim().toLowerCase() !== artistaActualLower
              ) || siguienteTrack;
          } else {
            proximoElegido = siguienteTrack;
          }
        }

        if (cambiaCancion && estado.actual?.id) {
          setAutoPlay(true);
          setOffsetSiguiente(0);
          if (tipo === 'SKIP') {
            setHistorialIds((prev) => [...prev.slice(-19), estado.actual.id]);
          }
        }

        if (tipo === 'DISLIKE') {
          const artistaRechazado =
            targetId === estado.actual?.id
              ? estado.actual?.artista
              : (estado.cola || []).find((t) => t.id === targetId)?.artista;
          const artistaRechazadoLower = artistaRechazado?.trim().toLowerCase();

          setEstado((prev) => {
            const artistaEnFavs =
              Boolean(artistaRechazadoLower) &&
              (prev.favoritos || []).some(
                (f) => f.artista?.trim().toLowerCase() === artistaRechazadoLower
              );
            const colaFiltrada = (prev.cola || []).filter((t) => {
              if (t.id === targetId) return false;
              if (
                !artistaEnFavs &&
                artistaRechazadoLower &&
                t.artista?.trim().toLowerCase() === artistaRechazadoLower
              ) {
                return false;
              }
              return true;
            });
            return {
              ...prev,
              cola: colaFiltrada,
              actual: cambiaCancion && proximoElegido ? proximoElegido : prev.actual,
            };
          });
        } else if (cambiaCancion && proximoElegido) {
          setEstado((prev) => ({ ...prev, actual: proximoElegido }));
        }

        if (cambiaCancion && proximoElegido?.youtubeId) {
          playerRef.current?.playVideo(proximoElegido.youtubeId);
          setProgreso({ current: 0, duration: 0 });
        }

        const nuevoEstado = await votarTrack(
          targetId,
          tipo,
          categoria,
          estado.actual?.id,
          sintoniaRef.current
        );
        setEstado((prev) => {
          if (seleccionSeqRef.current !== miSeq) {
            return mezclarMetadataSinPisarActual(prev, nuevoEstado);
          }
          return {
            ...nuevoEstado,
            actual: cambiaCancion
              ? (proximoElegido || nuevoEstado.actual)
              : (prev.actual || nuevoEstado.actual),
          };
        });
        if (seleccionSeqRef.current === miSeq) {
          setOffsetSiguiente(0);
        }

        const trackRef = proximoElegido || nuevoEstado.actual;
        const catRef = categoria || trackRef?.categoria;
        const ahoraMs = Date.now();
        if (
          seleccionSeqRef.current === miSeq &&
          (esFinDeCancion || cambiaCancion) &&
          !autoDescubriendoRef.current &&
          ahoraMs - ultimoAutoDescubrirTsRef.current >= 22000 &&
          necesitaRecargaRecomendaciones(
            nuevoEstado.cola,
            trackRef || trackRef?.id,
            catRef,
            nuevoEstado.usaGeminiIa
          )
        ) {
          autoDescubriendoRef.current = true;
          ultimoAutoDescubrirTsRef.current = ahoraMs;
          descubrirVideos(categoria, '', trackRef?.id, '', sintoniaRef.current)
            .then((res) => {
              if (res?.nuevosAgregados > 0 && res.estado) {
                setEstado((prev) => {
                  if (seleccionSeqRef.current !== miSeq) {
                    return mezclarMetadataSinPisarActual(prev, res.estado);
                  }
                  return {
                    ...res.estado,
                    actual: prev.actual || res.estado.actual,
                  };
                });
              }
            })
            .catch(() => {})
            .finally(() => {
              autoDescubriendoRef.current = false;
            });
        }
      } catch (err) {
        setError(err.message || 'No se pudo registrar el voto');
      } finally {
        setProcesandoVoto(false);
      }
    },
    [
      estado.actual,
      estado.cola,
      procesandoVoto,
      categoria,
      siguienteTrack,
      candidatosSiguientes,
      soloFavoritos,
    ]
  );

  const manejarToggleLike = useCallback(
    async (trackIdOpcional) => {
      const targetId = trackIdOpcional || estado.actual?.id;
      if (!targetId || likesEnVueloRef.current.has(targetId)) return;
      likesEnVueloRef.current.add(targetId);

      const yaEsFav = favoritosIds.has(targetId);
      const tipo = yaEsFav ? 'UNLIKE' : 'LIKE';
      setError('');

      // Cambio optimista inmediato en 0ms: 1er clic pone verde oscuro, 2do clic saca color y quita de favoritos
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
          ...(prev.topEscuchadas || []),
          ...(busquedaActiva?.resultados || []),
        ].filter(Boolean);
        const hallado = candidatos.find((t) => t.id === targetId);
        return hallado ? { ...prev, favoritos: [hallado, ...favs] } : prev;
      });

      try {
        const nuevoEstado = await votarTrack(
          targetId,
          tipo,
          categoria,
          estado.actual?.id,
          sintoniaRef.current
        );
        setEstado((prev) => ({
          ...nuevoEstado,
          actual: prev.actual || nuevoEstado.actual,
          cola: prev.cola && prev.cola.length > 0 ? prev.cola : nuevoEstado.cola,
        }));

        const ahoraLikeMs = Date.now();
        if (
          tipo === 'LIKE' &&
          !autoDescubriendoRef.current &&
          ahoraLikeMs - ultimoAutoDescubrirTsRef.current >= 22000 &&
          necesitaRecargaRecomendaciones(
            nuevoEstado.cola,
            estado.actual || estado.actual?.id,
            categoria || estado.actual?.categoria,
            nuevoEstado.usaGeminiIa
          )
        ) {
          autoDescubriendoRef.current = true;
          ultimoAutoDescubrirTsRef.current = ahoraLikeMs;
          descubrirVideos(categoria, '', estado.actual?.id, '', sintoniaRef.current)
            .then((res) => {
              if (res?.nuevosAgregados > 0 && res.estado) {
                setEstado((prev) => {
                  const idsActuales = new Set((prev.cola || []).map((t) => t.id));
                  const extras = (res.estado.cola || []).filter((t) => !idsActuales.has(t.id));
                  return {
                    ...res.estado,
                    actual: prev.actual || res.estado.actual,
                    cola: [...(prev.cola || []), ...extras],
                  };
                });
              }
            })
            .catch(() => {})
            .finally(() => {
              autoDescubriendoRef.current = false;
            });
        }
      } catch (err) {
        setError(err.message || 'No se pudo actualizar tus Me gusta');
        cargarEstado(categoria, estado.actual?.id, true);
      } finally {
        likesEnVueloRef.current.delete(targetId);
      }
    },
    [estado.actual, favoritosIds, busquedaActiva, categoria, cargarEstado]
  );

  const manejarAnterior = useCallback(() => {
    if (historialIds.length === 0) return;
    const prevId = historialIds[historialIds.length - 1];
    seleccionSeqRef.current += 1;
    const miSeq = seleccionSeqRef.current;

    const pool = [
      ...(estado.cola || []),
      ...(estado.favoritos || []),
      ...(estado.topEscuchadas || []),
    ].filter(Boolean);
    const hallado = pool.find((t) => t.id === prevId);

    setHistorialIds((prev) => prev.slice(0, -1));
    setAutoPlay(true);
    setProgreso({ current: 0, duration: 0 });
    if (hallado) {
      setEstado((prev) => ({ ...prev, actual: hallado }));
      if (hallado.youtubeId) {
        playerRef.current?.playVideo(hallado.youtubeId);
      }
    }
    cargarEstado(categoria, prevId, false, miSeq);
  }, [historialIds, estado.cola, estado.favoritos, estado.topEscuchadas, categoria, cargarEstado]);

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
    (id, forzarSoloFavoritos = false) => {
      if (forzarSoloFavoritos || vista === 'favoritos') {
        setSoloFavoritos(true);
      }
      seleccionSeqRef.current += 1;
      const miSeq = seleccionSeqRef.current;

      const pool = [
        siguienteTrack,
        ...(busquedaActiva?.resultados || []),
        ...(estado.cola || []),
        ...(estado.favoritos || []),
        ...(estado.topEscuchadas || []),
      ].filter(Boolean);
      const trackElegido = pool.find((t) => t.id === id);

      if (estado.actual?.id && estado.actual.id !== id) {
        setHistorialIds((prev) => [...prev.slice(-19), estado.actual.id]);
      }
      setAutoPlay(true);
      setVerVideo(true);
      setOffsetSiguiente(0);
      setProgreso({ current: 0, duration: 0 });

      if (trackElegido?.youtubeId) {
        playerRef.current?.playVideo(trackElegido.youtubeId);
      }

      if (trackElegido) {
        setEstado((prev) => ({ ...prev, actual: trackElegido }));
      }

      if (window.innerWidth <= 900) {
        setReproductorExpandido(true);
      } else {
        heroSectionRef.current?.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
      }

      // Refrescar la cola al cambiar de canción para que los 12 cuadros reflejen 100% el nuevo estilo y artista
      cargarEstado(categoria, id, false, miSeq).then((data) => {
        if (seleccionSeqRef.current !== miSeq) return;
        const catElegida = trackElegido?.categoria || data?.actual?.categoria;
        const ahoraElegirMs = Date.now();
        if (!catElegida || autoDescubriendoRef.current) return;
        if (
          ahoraElegirMs - ultimoAutoDescubrirTsRef.current >= 8000 &&
          necesitaRecargaRecomendaciones(
            data?.cola,
            trackElegido || data?.actual || id,
            catElegida,
            Boolean(data?.usaGeminiIa ?? estado.usaGeminiIa)
          )
        ) {
          autoDescubriendoRef.current = true;
          ultimoAutoDescubrirTsRef.current = ahoraElegirMs;
          descubrirVideos(categoria || catElegida, '', id, '', sintoniaRef.current)
            .then((res) => {
              if (res?.nuevosAgregados > 0 && res.estado) {
                setEstado((prev) => {
                  if (seleccionSeqRef.current !== miSeq) {
                    return mezclarMetadataSinPisarActual(prev, res.estado);
                  }
                  return {
                    ...res.estado,
                    actual: prev.actual || res.estado.actual,
                  };
                });
              }
            })
            .catch(() => {})
            .finally(() => {
              autoDescubriendoRef.current = false;
            });
        }
      });
    },
    [
      siguienteTrack,
      busquedaActiva,
      estado.cola,
      estado.favoritos,
      estado.topEscuchadas,
      estado.actual,
      categoria,
      cargarEstado,
      vista,
    ]
  );

  function cambiarCategoria(nuevaCat) {
    setVista('inicio');
    setBusquedaActiva(null);
    setModoAnimo('');
    setSoloFavoritos(false);
    setCategoria(nuevaCat);
    setAviso('');
    cargarEstado(nuevaCat, estado.actual?.id, false);
  }

  function cambiarSintonia(nuevaSintonia) {
    setVista('inicio');
    setBusquedaActiva(null);
    setSoloFavoritos(false);
    setSintonia(nuevaSintonia);
    sintoniaRef.current = nuevaSintonia;
    setOffsetSiguiente(0);
    cargarEstado(categoria, estado.actual?.id, false, null, nuevaSintonia);
  }

  function alternarModoAnimo(idModo) {
    setVista('inicio');
    setBusquedaActiva(null);
    setCategoria('');
    setAviso('');
    setSoloFavoritos(false);
    setOffsetSiguiente(0);

    const activando = idModo !== modoAnimo;
    setModoAnimo((prev) => (prev === idModo ? '' : idModo));

    if (activando) {
      const modo = MODOS_ANIMO.find((m) => m.id === idModo);
      const catsModo = new Set(modo?.categorias || []);
      const enModo = (estado.cola || []).filter((t) => catsModo.has(t.categoria)).length;
      if (modo && enModo < 6 && !autoDescubriendoRef.current) {
        const seq = seleccionSeqRef.current;
        autoDescubriendoRef.current = true;
        ultimoAutoDescubrirTsRef.current = Date.now();
        descubrirVideos(modo.categorias[0], '', estado.actual?.id, '', sintoniaRef.current)
          .then((res) => {
            if (res?.nuevosAgregados > 0 && res.estado) {
              setEstado((prev) => {
                if (seleccionSeqRef.current !== seq) {
                  return mezclarMetadataSinPisarActual(prev, res.estado);
                }
                return {
                  ...res.estado,
                  actual: prev.actual || res.estado.actual,
                };
              });
            }
          })
          .catch(() => {})
          .finally(() => {
            autoDescubriendoRef.current = false;
          });
      }
    }
  }

  async function manejarAgregar(payload) {
    const creado = await agregarTrack(payload);
    setCategoria('');
    setModoAnimo('');
    setSoloFavoritos(false);
    setBusquedaActiva(null);
    setVista('inicio');
    setAviso(`Agregado: ${creado.titulo}`);
    const conservarActual = reproduciendo && estado.actual?.id ? estado.actual.id : creado.id;
    await cargarEstado('', conservarActual, false);
  }

  async function ejecutarBusquedaTermino(terminoLimpio) {
    if (!terminoLimpio) {
      if (busquedaActiva) setBusquedaActiva(null);
      return;
    }
    if (descubriendo) return;
    setDescubriendo(true);
    setError('');
    setAviso('');
    setSoloFavoritos(false);
    setVista('inicio');
    try {
      // Búsqueda siempre global (sin quedar bloqueada por un chip de género previo)
      const res = await descubrirVideos('', terminoLimpio, estado.actual?.id, '', sintoniaRef.current);
      setEstado((prev) => ({
        ...res.estado,
        actual: prev.actual || res.estado.actual,
      }));
      const resultados = res.resultadosBusqueda || [];
      setBusquedaActiva({ termino: terminoLimpio, resultados });
      setAviso(
        resultados.length > 0
          ? `Mostrando ${resultados.length} resultados para "${terminoLimpio}" (${res.fuente}).`
          : `Sin resultados para "${terminoLimpio}".`
      );
    } catch (err) {
      setError(err.message || 'No se pudo completar la búsqueda');
    } finally {
      setDescubriendo(false);
    }
  }

  async function manejarBuscar(e) {
    if (e) e.preventDefault();
    await ejecutarBusquedaTermino(consulta.trim());
  }

  function buscarArtistaRapido(artista) {
    if (!artista) return;
    setConsulta(artista);
    ejecutarBusquedaTermino(artista);
  }

  const listaVisible = useMemo(() => {
    if (vista === 'favoritos') {
      return favoritosFiltrados;
    }
    if (busquedaActiva) {
      return busquedaActiva.resultados || [];
    }
    return verTodos ? colaFiltradaInicio : colaFiltradaInicio.slice(0, 12);
  }, [vista, busquedaActiva, colaFiltradaInicio, favoritosFiltrados, verTodos]);

  function reproducirFavoritoAleatorio() {
    const base = favoritosFiltrados.length > 0 ? favoritosFiltrados : estado.favoritos || [];
    if (base.length === 0) return;
    const candidatos = base.filter((t) => t.id !== estado.actual?.id);
    const pool = candidatos.length > 0 ? candidatos : base;
    const elegido = pool[Math.floor(Math.random() * pool.length)];
    if (elegido) {
      setSoloFavoritos(true);
      elegirCancion(elegido.id, true);
    }
  }

  async function manejarDescubrir() {
    if (descubriendo) return;
    setDescubriendo(true);
    setError('');
    setAviso('');
    setSoloFavoritos(false);
    setBusquedaActiva(null);
    try {
      const idsEnPantalla = listaVisible.map((t) => t.id).join(',');
      const res = await descubrirVideos(
        categoria,
        '',
        estado.actual?.id,
        idsEnPantalla,
        sintoniaRef.current
      );
      setEstado((prev) => ({
        ...res.estado,
        actual: prev.actual || res.estado.actual,
      }));
      setOffsetSiguiente(0);
      setAviso(
        res.nuevosAgregados > 0
          ? `Recomendaciones renovadas (+${res.nuevosAgregados} temas nuevos de ${res.fuente}).`
          : `Recomendaciones renovadas con música fresca de tu catálogo.`
      );
    } catch (err) {
      setError(err.message || 'No se pudieron actualizar las recomendaciones');
    } finally {
      setDescubriendo(false);
    }
  }

  async function manejarLoginExitoso(authData) {
    setMensajeAuth('');
    setError('');
    setAviso('');
    setVista('inicio');
    setSoloFavoritos(false);
    setCategoria('');
    setCategoriaFav('');
    setModoAnimo('');
    setSintonia('');
    sintoniaRef.current = '';
    setBusquedaActiva(null);
    setConsulta('');
    setHistorialIds([]);
    setOffsetSiguiente(0);
    setProgreso({ current: 0, duration: 0 });
    setTemasSesion(1);
    ultimoContadoRef.current = null;
    seleccionSeqRef.current += 1;

    setAuth(authData);
    const cache = leerEstadoCache(authData?.usuarioId);
    if (cache) {
      setEstado(cache);
      estadoActualRef.current = cache.actual;
    } else {
      setEstado(ESTADO_VACIO);
      estadoActualRef.current = null;
    }
    await cargarDatosUsuarioAutenticado(cache?.actual?.id || null);
  }

  async function manejarLogout() {
    if (reproduciendo || escuchaAccRef.current.segundos >= 1) {
      enviarEscuchaPendiente(false);
    }
    setReproduciendo(false);
    setAutoPlay(false);
    setBuffering(false);
    setReproductorExpandido(false);
    setProgreso({ current: 0, duration: 0 });
    await cerrarSesion();
    escuchaAccRef.current = { trackId: null, segundos: 0 };
    ultimoContadoRef.current = null;
    estadoActualRef.current = null;
    seleccionSeqRef.current += 1;
    setEstado(ESTADO_VACIO);
    setHistorialIds([]);
    setBusquedaActiva(null);
    setConsulta('');
    setSoloFavoritos(false);
    setSintonia('');
    sintoniaRef.current = '';
    setAviso('');
    setError('');
    setMensajeAuth('Cerraste la sesión.');
    setAuth((prev) => ({
      ...prev,
      autenticado: false,
      usuarioId: '',
      nombre: '',
      avatarUrl: '',
    }));
  }

  async function manejarSincronizarYoutube() {
    if (descubriendo) return;
    setDescubriendo(true);
    setError('');
    setAviso('');
    try {
      const res = await sincronizarLikesYoutube(estado.actual?.id);
      if (res?.estado) {
        setEstado((prev) => ({
          ...res.estado,
          actual: prev.actual || res.estado.actual,
        }));
      }
      setAviso(
        res?.nuevosAgregados > 0
          ? `Sincronizados +${res.nuevosAgregados} temas desde tus Me gusta de YouTube.`
          : 'Tus Me gusta de YouTube ya están al día.'
      );
    } catch (err) {
      setError(err.message || 'No se pudo sincronizar tu cuenta de YouTube');
    } finally {
      setDescubriendo(false);
    }
  }

  const actual = estado.actual;
  const esActualFav = actual ? favoritosIds.has(actual.id) : false;
  const nombreModo = MODOS_ANIMO.find((m) => m.id === modoAnimo)?.label || '';
  const mostrarBotonBuscar = buscadorEnfocado || consulta.trim().length > 0;
  const totalVistaInicio = colaFiltradaInicio.length;
  const duracionMax = progreso.duration > 0 ? Math.floor(progreso.duration) : 0;
  const pctHero = duracionMax > 0 ? Math.min(100, Math.max(0, ((progreso.current || 0) / duracionMax) * 100)) : 0;
  const segundosRestantes =
    duracionMax > 0 ? Math.max(0, Math.ceil(duracionMax - (progreso.current || 0))) : null;
  const avisoFinProximo =
    reproduciendo && segundosRestantes !== null && segundosRestantes > 0 && segundosRestantes <= 12;

  const handleProgress = useCallback((current, duration) => {
    setProgreso({ current, duration });
  }, []);

  const handlePlayingChange = useCallback((playing) => {
    setReproduciendo(playing);
    if (playing) {
      erroresSeguidosRef.current = 0;
    }
  }, []);

  const manejarErrorVideo = useCallback(() => {
    const ahora = Date.now();
    if (ahora - ultimoAutoSkipTsRef.current < 1500) return;
    if (erroresSeguidosRef.current >= 3) {
      setError('Varios videos seguidos restringieron reproducción externa. Elegí otro tema.');
      return;
    }
    ultimoAutoSkipTsRef.current = ahora;
    erroresSeguidosRef.current += 1;
    setAviso('Video restringido fuera de YouTube · Pasando a la siguiente canción...');
    manejarVoto('SKIP', null, true);
  }, [manejarVoto]);

  useEffect(() => {
    function manejarTeclado(e) {
      if (!auth.autenticado) return;
      if (e.ctrlKey || e.metaKey || e.altKey) return;
      const tag = e.target?.tagName;
      const editandoTexto =
        tag === 'INPUT' ||
        tag === 'TEXTAREA' ||
        tag === 'SELECT' ||
        e.target?.isContentEditable;

      if (editandoTexto) {
        if (e.key === 'Escape') {
          e.target.blur();
        }
        return;
      }

      if (e.key === '/') {
        e.preventDefault();
        searchInputRef.current?.focus();
        return;
      }

      if (e.key === 'Escape' && reproductorExpandido) {
        setReproductorExpandido(false);
        return;
      }

      if (!actual) return;

      const key = e.key.toLowerCase();
      if (e.code === 'Space' || key === 'k') {
        e.preventDefault();
        playerRef.current?.togglePlay();
      } else if (key === 'j' || e.key === 'ArrowLeft') {
        if (duracionMax > 0) {
          e.preventDefault();
          playerRef.current?.seekTo(Math.max(0, (progreso.current || 0) - 10));
        }
      } else if (key === 'l' || e.key === 'ArrowRight') {
        if (duracionMax > 0) {
          e.preventDefault();
          playerRef.current?.seekTo(Math.min(duracionMax, (progreso.current || 0) + 10));
        }
      } else if (key === 'n') {
        e.preventDefault();
        manejarVoto('SKIP');
      } else if (key === 'p') {
        e.preventDefault();
        manejarAnterior();
      } else if (key === 'f') {
        e.preventDefault();
        manejarToggleLike(actual.id);
      } else if (key === 'm') {
        e.preventDefault();
        setSilenciado((s) => !s);
      } else if (key === 'v') {
        e.preventDefault();
        setVerVideo((v) => !v);
      }
    }

    window.addEventListener('keydown', manejarTeclado);
    return () => window.removeEventListener('keydown', manejarTeclado);
  }, [
    auth.autenticado,
    actual,
    duracionMax,
    progreso.current,
    reproductorExpandido,
    manejarVoto,
    manejarAnterior,
    manejarToggleLike,
  ]);

  useEffect(() => {
    if (!actual || !('mediaSession' in navigator)) return;
    try {
      const artwork = `https://i.ytimg.com/vi/${actual.youtubeId}/hqdefault.jpg`;
      navigator.mediaSession.metadata = new window.MediaMetadata({
        title: actual.titulo,
        artist: actual.artista,
        album: 'Drive Music',
        artwork: [{ src: artwork, sizes: '480x360', type: 'image/jpeg' }],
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
        playerRef.current?.seekTo(
          Math.min(progreso.duration || progreso.current + offset, progreso.current + offset)
        );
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

  const actividadRed = cargando || descubriendo || procesandoVoto || buffering;
  const esSesionGoogle =
    Boolean(auth.usuarioId?.startsWith('google:')) ||
    Boolean(auth.avatarUrl) ||
    Boolean(auth.oauthConectado);
  const etiquetaUsuario = auth.usuarioId?.startsWith('google:')
    ? auth.nombre || auth.usuarioId
    : auth.usuarioId || auth.nombre;

  if (verificandoSesion) {
    return (
      <div className="auth-loading-screen">
        <div className="yt-top-loader yt-top-loader--active" aria-hidden="true" />
        <BrandLogo className="infinix-auth-logo" />
      </div>
    );
  }

  if (!auth.autenticado) {
    return (
      <LoginView
        onLoginExitoso={manejarLoginExitoso}
        mensajeInicial={mensajeAuth}
        oauthHabilitado={auth.oauthHabilitado}
        apiBase={API_BASE}
      />
    );
  }

  return (
    <div className={`spotify-shell ${reproductorExpandido ? 'spotify-shell--player-expanded' : ''}`}>
      <div
        className={`yt-top-loader ${actividadRed ? 'yt-top-loader--active' : ''}`}
        aria-hidden="true"
      />
      <aside className="sidebar">
        <div className="sidebar-brand">
          <BrandLogo className="brand-logo" />
          <div>
            <h1>Drive Music</h1>
            <span className="brand-sub">Tu radio inteligente</span>
          </div>
          <div className="mobile-user-bar">
            <span className="mobile-user-name" title={etiquetaUsuario}>
              {etiquetaUsuario}
            </span>
            <button type="button" className="mobile-logout-btn" onClick={manejarLogout}>
              Salir
            </button>
          </div>
        </div>

        <nav className="sidebar-nav" aria-label="Menú principal">
          <button
            type="button"
            className={`nav-btn ${vista === 'inicio' && !busquedaActiva ? 'nav-btn--active' : ''}`}
            onClick={() => {
              setVista('inicio');
              setSoloFavoritos(false);
              setBusquedaActiva(null);
              cargarEstado(categoria, estado.actual?.id, false);
            }}
          >
            <span className="nav-label-full">Inicio · Para vos</span>
            <span className="nav-label-short">Inicio</span>
          </button>
          <button
            type="button"
            className={`nav-btn ${vista === 'favoritos' ? 'nav-btn--active' : ''}`}
            onClick={() => {
              setVista('favoritos');
              if (window.innerWidth <= 900) {
                setTimeout(() => catalogSectionRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' }), 40);
              }
            }}
          >
            <span>Me gustaron</span>
            <span className="nav-count">{estado.favoritos?.length ?? 0}</span>
          </button>
          <button
            type="button"
            className={`nav-btn ${vista === 'escuchadas' ? 'nav-btn--active' : ''}`}
            onClick={() => {
              setVista('escuchadas');
              if (window.innerWidth <= 900) {
                setTimeout(() => catalogSectionRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' }), 40);
              }
            }}
          >
            <span>Más escuchadas</span>
            {estado.topEscuchadas?.length > 0 ? (
              <span className="nav-count">{estado.topEscuchadas.length}</span>
            ) : null}
          </button>
          <button
            type="button"
            className="nav-btn"
            onClick={() => setMostrarAgregar((v) => !v)}
          >
            <span className="nav-label-full">+ Agregar link de YouTube</span>
            <span className="nav-label-short">+ Agregar</span>
          </button>
        </nav>

        <TasteProfile
          afinidad={estado.afinidad}
          artistasFavoritos={estado.artistasFavoritos}
          temasSesion={temasSesion}
          totalFavoritos={estado.favoritos?.length ?? 0}
          minutosEscuchadosTotales={estado.minutosEscuchadosTotales || 0}
          topEscuchadas={estado.topEscuchadas || []}
          onBuscarArtista={buscarArtistaRapido}
          onElegirCancion={elegirCancion}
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
              <div className="search-input-wrap">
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
                {!buscadorEnfocado && !consulta ? (
                  <kbd className="search-kbd" aria-hidden="true" title="Presioná / para buscar">
                    /
                  </kbd>
                ) : null}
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
              </div>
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
                  <span className="btn-discover-full">
                    {descubriendo ? 'Cargando...' : 'Descubrir para vos'}
                  </span>
                  <span className="btn-discover-short">
                    {descubriendo ? '...' : 'Descubrir'}
                  </span>
                </button>
              )}
            </form>

            <div className="topbar-right">
              {esSesionGoogle ? (
                <button
                  type="button"
                  className="btn-dark btn-sync-yt"
                  disabled={descubriendo}
                  onClick={manejarSincronizarYoutube}
                  title="Importar canciones con Me gusta de tu cuenta de YouTube"
                >
                  ↻ Mis Me gusta YT
                </button>
              ) : null}
              <div className="user-pill">
                {auth.avatarUrl ? (
                  <img src={auth.avatarUrl} alt="" className="user-avatar" />
                ) : null}
                <span>Hola, {etiquetaUsuario}</span>
                <button type="button" className="btn-ghost" onClick={manejarLogout}>
                  Salir
                </button>
              </div>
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

          {cargando && !actual ? (
            <div className="hero-skeleton" aria-hidden="true">
              <div className="skeleton-block hero-skeleton-video" />
              <div className="hero-skeleton-info">
                <div className="skeleton-block skeleton-line skeleton-line--xs" />
                <div className="skeleton-block skeleton-line skeleton-line--lg" />
                <div className="skeleton-block skeleton-line skeleton-line--sm" />
                <div className="hero-skeleton-pills">
                  <div className="skeleton-block skeleton-pill" />
                  <div className="skeleton-block skeleton-pill" />
                </div>
              </div>
            </div>
          ) : null}

          {actual ? (
            <section
              ref={heroSectionRef}
              className={`hero-video-section ${!verVideo ? 'hero-video-section--audio' : ''} ${reproductorExpandido ? 'hero-video-section--expanded' : ''}`}
            >
              <div className="hero-expanded-header">
                <span className="hero-expanded-kicker">REPRODUCIENDO AHORA</span>
                <div className="hero-expanded-header-actions">
                  <button
                    type="button"
                    className={`btn-expanded-audio ${!verVideo ? 'btn-expanded-audio--active' : ''}`}
                    onClick={() => setVerVideo((v) => !v)}
                  >
                    {verVideo ? 'Solo audio' : 'Ver video'}
                  </button>
                  <button
                    type="button"
                    className="btn-minimize-player"
                    onClick={() => setReproductorExpandido(false)}
                  >
                    ⌄ Minimizar
                  </button>
                </div>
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
                  onEnded={manejarFinDeCancion}
                  onErrorVideo={manejarErrorVideo}
                  onPlayingChange={handlePlayingChange}
                  onBufferingChange={setBuffering}
                  onProgress={handleProgress}
                />
                {!verVideo ? (
                  <button
                    type="button"
                    className="audio-cover-overlay"
                    onClick={() => setVerVideo(true)}
                    title="Mostrar video (V)"
                    aria-label="Mostrar video"
                  >
                    <img
                      src={`https://i.ytimg.com/vi/${actual.youtubeId}/hqdefault.jpg`}
                      alt=""
                      className="audio-cover-img"
                    />
                    <span className="audio-cover-badge">AUDIO</span>
                  </button>
                ) : null}
              </div>
              <div className="hero-info">
                <div className="hero-kicker-row">
                  <span className={`eq-bars ${reproduciendo ? 'eq-bars--playing' : ''}`} aria-hidden="true">
                    <span />
                    <span />
                    <span />
                    <span />
                  </span>
                  <span className="hero-kicker">
                    {reproduciendo ? 'SONANDO AHORA' : 'LISTO PARA REPRODUCIR'}
                  </span>
                </div>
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

                {siguienteTrack ? (
                  <div className={`up-next-box ${avisoFinProximo ? 'up-next-box--soon' : ''}`}>
                    <img
                      src={`https://i.ytimg.com/vi/${siguienteTrack.youtubeId}/mqdefault.jpg`}
                      alt=""
                      className="up-next-thumb"
                    />
                    <div className="up-next-meta">
                      <span className="up-next-kicker">
                        {avisoFinProximo
                          ? `A continuación en ${segundosRestantes}s`
                          : soloFavoritos
                            ? 'A continuación · Tus Me gusta'
                            : nombreModo
                              ? `A continuación · ${nombreModo}`
                              : 'A continuación'}
                      </span>
                      <span className="up-next-title" title={siguienteTrack.titulo}>
                        {siguienteTrack.titulo}
                      </span>
                    </div>
                    <div className="up-next-actions">
                      <button
                        type="button"
                        className="up-next-btn"
                        onClick={() => setOffsetSiguiente((n) => n + 1)}
                        title="Elegir otra sugerencia para después"
                      >
                        Otra
                      </button>
                      <button
                        type="button"
                        className="up-next-btn up-next-btn--play"
                        onClick={() => elegirCancion(siguienteTrack.id)}
                        title="Reproducir esta canción ahora"
                      >
                        Sonar ya
                      </button>
                    </div>
                  </div>
                ) : null}
              </div>
            </section>
          ) : null}

          <section ref={catalogSectionRef} className="catalog-section">
            <div className="section-head">
              <h3>
                {vista === 'escuchadas'
                  ? 'Tus canciones más escuchadas'
                  : vista === 'favoritos'
                    ? 'Tus canciones favoritas'
                    : busquedaActiva
                      ? `Resultados para "${busquedaActiva.termino}"`
                      : 'Canciones nuevas para vos'}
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
                {vista === 'favoritos' && favoritosFiltrados.length > 1 ? (
                  <>
                    <button
                      type="button"
                      className={`btn-dark btn-radio-favs ${soloFavoritos ? 'btn-radio-favs--active' : ''}`}
                      onClick={() => {
                        if (!soloFavoritos) {
                          setSoloFavoritos(true);
                          setOffsetSiguiente(0);
                          const actualEnFavs = favoritosFiltrados.some((t) => t.id === actual?.id);
                          if (!actualEnFavs && favoritosFiltrados[0]) {
                            elegirCancion(favoritosFiltrados[0].id, true);
                          }
                        } else {
                          setSoloFavoritos(false);
                        }
                      }}
                    >
                      {soloFavoritos ? '● Radio Me gusta' : '▶ Reproducir todo'}
                    </button>
                    <button
                      type="button"
                      className="btn-dark btn-shuffle-favs"
                      onClick={reproducirFavoritoAleatorio}
                      title="Reproducir un tema al azar de tus Me gusta"
                    >
                      🔀 Aleatorio
                    </button>
                  </>
                ) : null}
                <span className="section-count">
                  {vista === 'escuchadas'
                    ? estado.topEscuchadas?.length || 0
                    : listaVisible.length}{' '}
                  temas
                </span>
              </div>
            </div>

            {vista === 'inicio' && !busquedaActiva ? (
              <>
                <div className="tuner-bar" role="group" aria-label="Sintonía del recomendador">
                  {MODOS_SINTONIA.map((modo) => {
                    const activo = sintonia === modo.id;
                    return (
                      <button
                        key={modo.id || 'para-vos'}
                        type="button"
                        title={modo.title}
                        aria-pressed={activo}
                        className={`tuner-pill ${activo ? 'tuner-pill--active' : ''}`}
                        onClick={() => cambiarSintonia(modo.id)}
                      >
                        {modo.label}
                      </button>
                    );
                  })}
                </div>

                <div className="mood-bar" role="group" aria-label="Modos de ánimo">
                  {MODOS_ANIMO.map((modo) => {
                    const activo = modoAnimo === modo.id;
                    return (
                      <button
                        key={modo.id}
                        type="button"
                        className={`mood-pill ${activo ? 'mood-pill--active' : ''}`}
                        onClick={() => alternarModoAnimo(modo.id)}
                      >
                        <span className="mood-dot" aria-hidden="true" />
                        <span>{modo.label}</span>
                      </button>
                    );
                  })}
                </div>

                <CategoryFilter
                  activa={categoria}
                  afinidad={estado.afinidad}
                  onSelect={cambiarCategoria}
                />
              </>
            ) : null}

            {vista === 'favoritos' && (estado.favoritos?.length || 0) > 0 ? (
              <CategoryFilter
                activa={categoriaFav}
                afinidad={estado.afinidad}
                onSelect={setCategoriaFav}
              />
            ) : null}

            {vista === 'escuchadas' ? (
              <TopListenedView
                topEscuchadas={estado.topEscuchadas || []}
                minutosEscuchadosTotales={estado.minutosEscuchadosTotales || 0}
                totalFavoritos={estado.favoritos?.length ?? 0}
                temasSesion={temasSesion}
                afinidad={estado.afinidad || {}}
                artistasFavoritos={estado.artistasFavoritos || []}
                actualId={actual?.id}
                reproduciendo={reproduciendo}
                favoritosIds={favoritosIds}
                onElegir={elegirCancion}
                onLike={(id) => manejarToggleLike(id)}
                onBuscarArtista={buscarArtistaRapido}
                onIrInicio={() => setVista('inicio')}
                onIrFavoritos={() => setVista('favoritos')}
              />
            ) : cargando && !actual ? (
              <div className="track-grid" aria-label="Cargando recomendaciones">
                {Array.from({ length: 8 }).map((_, idx) => (
                  <div key={idx} className="track-card track-card--skeleton" aria-hidden="true">
                    <div className="skeleton-block skeleton-cover" />
                    <div className="skeleton-block skeleton-line skeleton-line--md" />
                    <div className="skeleton-block skeleton-line skeleton-line--xs" />
                    <div className="skeleton-block skeleton-line skeleton-line--sm" />
                  </div>
                ))}
              </div>
            ) : (
              <>
                <TrackGrid
                  tracks={listaVisible}
                  actualId={actual?.id}
                  reproduciendo={reproduciendo}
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
                        : `Ver las ${totalVistaInicio} canciones nuevas`}
                    </button>
                  </div>
                ) : null}
              </>
            )}
          </section>

          <footer className="app-footer" aria-label="Pie de página">
            <div className="app-footer-brand">
              <BrandLogo className="app-footer-icon" />
              <span className="app-footer-name">Drive Music</span>
              <span className="app-footer-sep" aria-hidden="true">·</span>
              <span className="app-footer-copy">Tu radio inteligente · {new Date().getFullYear()}</span>
            </div>

            <div className="app-footer-credits">
              <span className="footer-pill">
                <span className="footer-fc-badge" aria-hidden="true">FC</span>
                <span>
                  Hecho por <strong>FC</strong>
                </span>
              </span>
              <span className="footer-pill footer-pill--gemini">
                <svg className="footer-gemini-icon" viewBox="0 0 24 24" aria-hidden="true">
                  <path
                    d="M12 2C12 7.52 16.48 12 22 12C16.48 12 12 16.48 12 22C12 16.48 7.52 12 2 12C7.52 12 12 7.52 12 2Z"
                    fill="currentColor"
                  />
                </svg>
                <span>
                  Modelo <strong>Gemini Carbon</strong>
                </span>
              </span>
            </div>
          </footer>
        </div>
      </main>

      <PlayerBar
        actual={actual}
        esFavorito={esActualFav}
        reproduciendo={reproduciendo}
        buffering={buffering}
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

import { useEffect, useImperativeHandle, useRef, forwardRef } from 'react';

let ytApiPromise = null;

function cargarYouTubeAPI() {
  if (window.YT && window.YT.Player) {
    return Promise.resolve(window.YT);
  }
  if (ytApiPromise) {
    return ytApiPromise;
  }

  ytApiPromise = new Promise((resolve) => {
    const prevCallback = window.onYouTubeIframeAPIReady;
    window.onYouTubeIframeAPIReady = () => {
      if (typeof prevCallback === 'function') prevCallback();
      resolve(window.YT);
    };

    const script = document.createElement('script');
    script.src = 'https://www.youtube.com/iframe_api';
    script.async = true;
    document.head.appendChild(script);
  });

  return ytApiPromise;
}

const YouTubePlayer = forwardRef(function YouTubePlayer(
  {
    youtubeId,
    autoPlay = false,
    volumen = 80,
    silenciado = false,
    puedeAnterior = false,
    onAnterior,
    onSiguiente,
    onEnded,
    onErrorVideo,
    onPlayingChange,
    onBufferingChange,
    onProgress,
  },
  ref
) {
  const containerRef = useRef(null);
  const playerRef = useRef(null);
  const playerReadyRef = useRef(false);
  const latestVideoIdRef = useRef(youtubeId);
  const autoPlayRef = useRef(autoPlay);
  const volumenRef = useRef(volumen);
  const silenciadoRef = useRef(silenciado);
  const onEndedRef = useRef(onEnded);
  const onErrorVideoRef = useRef(onErrorVideo);
  const onPlayingChangeRef = useRef(onPlayingChange);
  const onBufferingChangeRef = useRef(onBufferingChange);
  const onProgressRef = useRef(onProgress);

  useEffect(() => {
    onEndedRef.current = onEnded;
  }, [onEnded]);

  useEffect(() => {
    onErrorVideoRef.current = onErrorVideo;
  }, [onErrorVideo]);

  useEffect(() => {
    onPlayingChangeRef.current = onPlayingChange;
  }, [onPlayingChange]);

  useEffect(() => {
    onBufferingChangeRef.current = onBufferingChange;
  }, [onBufferingChange]);

  useEffect(() => {
    onProgressRef.current = onProgress;
  }, [onProgress]);

  useEffect(() => {
    autoPlayRef.current = autoPlay;
  }, [autoPlay]);

  useEffect(() => {
    volumenRef.current = volumen;
    silenciadoRef.current = silenciado;
    const p = playerRef.current;
    if (!p || !playerReadyRef.current) return;
    if (typeof p.setVolume === 'function') p.setVolume(volumen);
    if (silenciado && typeof p.mute === 'function') p.mute();
    if (!silenciado && typeof p.unMute === 'function') p.unMute();
  }, [volumen, silenciado]);

  useImperativeHandle(ref, () => ({
    togglePlay() {
      const p = playerRef.current;
      if (!p || !playerReadyRef.current || typeof p.getPlayerState !== 'function') return;
      const state = p.getPlayerState();
      if (state === 1) {
        p.pauseVideo();
      } else {
        p.playVideo();
      }
    },
    seekTo(seconds) {
      const p = playerRef.current;
      if (!p || !playerReadyRef.current || typeof p.seekTo !== 'function') return;
      p.seekTo(seconds, true);
      if (typeof onProgressRef.current === 'function') {
        const dur = typeof p.getDuration === 'function' ? p.getDuration() || 0 : 0;
        onProgressRef.current(seconds, dur);
      }
    },
    playVideo(nextVideoId) {
      if (!nextVideoId) return;
      autoPlayRef.current = true;
      latestVideoIdRef.current = nextVideoId;
      const p = playerRef.current;
      if (p && playerReadyRef.current && typeof p.loadVideoById === 'function') {
        p.loadVideoById(nextVideoId);
        if (typeof onProgressRef.current === 'function') onProgressRef.current(0, 0);
      }
    },
  }));

  useEffect(() => {
    latestVideoIdRef.current = youtubeId;
    if (!youtubeId) return;

    let cancelado = false;

    if (playerRef.current && playerReadyRef.current) {
      const currentLoadedId =
        typeof playerRef.current.getVideoData === 'function'
          ? playerRef.current.getVideoData()?.video_id
          : null;
      const state =
        typeof playerRef.current.getPlayerState === 'function'
          ? playerRef.current.getPlayerState()
          : -1;
      if (currentLoadedId === youtubeId && (state === 1 || state === 3)) {
        return;
      }

      if (autoPlayRef.current && typeof playerRef.current.loadVideoById === 'function') {
        playerRef.current.loadVideoById(youtubeId);
      } else if (typeof playerRef.current.cueVideoById === 'function') {
        playerRef.current.cueVideoById(youtubeId);
        if (typeof onPlayingChangeRef.current === 'function') onPlayingChangeRef.current(false);
      }
      if (typeof onProgressRef.current === 'function') onProgressRef.current(0, 0);
      return;
    }

    if (playerRef.current) {
      return;
    }

    cargarYouTubeAPI().then((YT) => {
      if (cancelado || !containerRef.current || playerRef.current) return;

      const idInicial = latestVideoIdRef.current;
      playerRef.current = new YT.Player(containerRef.current, {
        videoId: idInicial,
        width: '100%',
        height: '100%',
        playerVars: {
          autoplay: autoPlayRef.current ? 1 : 0,
          rel: 0,
          modestbranding: 1,
          playsinline: 1,
          iv_load_policy: 3,
          origin: window.location.origin,
        },
        events: {
          onReady: (event) => {
            playerReadyRef.current = true;
            event.target.setVolume(volumenRef.current);
            if (silenciadoRef.current) event.target.mute();
            if (latestVideoIdRef.current && latestVideoIdRef.current !== idInicial) {
              if (autoPlayRef.current) {
                event.target.loadVideoById(latestVideoIdRef.current);
              } else {
                event.target.cueVideoById(latestVideoIdRef.current);
              }
            }
          },
          onStateChange: (event) => {
            if (typeof onBufferingChangeRef.current === 'function') {
              onBufferingChangeRef.current(event.data === YT.PlayerState.BUFFERING);
            }
            if (typeof onPlayingChangeRef.current === 'function') {
              onPlayingChangeRef.current(event.data === YT.PlayerState.PLAYING);
            }
            if (event.data === YT.PlayerState.ENDED && typeof onEndedRef.current === 'function') {
              onEndedRef.current();
            }
          },
          onError: (event) => {
            if (typeof onBufferingChangeRef.current === 'function') {
              onBufferingChangeRef.current(false);
            }
            if (typeof onPlayingChangeRef.current === 'function') {
              onPlayingChangeRef.current(false);
            }
            if (typeof onErrorVideoRef.current === 'function') {
              onErrorVideoRef.current(event?.data);
            }
          },
        },
      });
    });

    return () => {
      cancelado = true;
    };
  }, [youtubeId]);

  useEffect(() => {
    const timer = setInterval(() => {
      const p = playerRef.current;
      if (!p || !playerReadyRef.current || typeof p.getCurrentTime !== 'function') return;
      if (typeof onProgressRef.current === 'function') {
        const current = p.getCurrentTime() || 0;
        const duration = p.getDuration() || 0;
        onProgressRef.current(current, duration);
      }
    }, 250);
    return () => clearInterval(timer);
  }, []);

  useEffect(() => {
    return () => {
      playerReadyRef.current = false;
      if (playerRef.current && typeof playerRef.current.destroy === 'function') {
        playerRef.current.destroy();
        playerRef.current = null;
      }
    };
  }, []);

  return (
    <div className="player-frame">
      <div ref={containerRef} className="player-mount" />
      {onAnterior && puedeAnterior ? (
        <button
          type="button"
          className="video-nav-btn video-nav-prev"
          onClick={onAnterior}
          title="Canción anterior"
          aria-label="Canción anterior"
        >
          ⏮
        </button>
      ) : null}
      {onSiguiente ? (
        <button
          type="button"
          className="video-nav-btn video-nav-next"
          onClick={onSiguiente}
          title="Siguiente canción"
          aria-label="Siguiente canción"
        >
          ⏭
        </button>
      ) : null}
    </div>
  );
});

export default YouTubePlayer;

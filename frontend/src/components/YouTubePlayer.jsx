import { useEffect, useRef } from 'react';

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

export default function YouTubePlayer({ youtubeId, onEnded }) {
  const containerRef = useRef(null);
  const playerRef = useRef(null);
  const playerReadyRef = useRef(false);
  const latestVideoIdRef = useRef(youtubeId);
  const onEndedRef = useRef(onEnded);

  useEffect(() => {
    onEndedRef.current = onEnded;
  }, [onEnded]);

  useEffect(() => {
    latestVideoIdRef.current = youtubeId;
    if (!youtubeId) return;

    let cancelado = false;

    if (playerRef.current && playerReadyRef.current && typeof playerRef.current.cueVideoById === 'function') {
      playerRef.current.cueVideoById(youtubeId);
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
          autoplay: 0,
          rel: 0,
          modestbranding: 1,
          origin: window.location.origin,
        },
        events: {
          onReady: (event) => {
            playerReadyRef.current = true;
            if (latestVideoIdRef.current && latestVideoIdRef.current !== idInicial) {
              event.target.cueVideoById(latestVideoIdRef.current);
            }
          },
          onStateChange: (event) => {
            if (event.data === YT.PlayerState.ENDED && typeof onEndedRef.current === 'function') {
              onEndedRef.current();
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
    </div>
  );
}

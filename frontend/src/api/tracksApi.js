export const API_BASE = import.meta.env.VITE_API_URL || '';

async function parseError(response) {
  try {
    const data = await response.json();
    return data.detail || data.title || 'Error en el servidor';
  } catch {
    return `Error HTTP ${response.status}`;
  }
}

export async function obtenerAuthStatus() {
  const res = await fetch(`${API_BASE}/api/auth/me`, { credentials: 'include' });
  if (!res.ok) throw new Error(await parseError(res));
  return res.json();
}

export async function cerrarSesion() {
  await fetch(`${API_BASE}/api/auth/logout`, {
    method: 'POST',
    credentials: 'include',
  });
}

export async function obtenerEstado(categoria, actualId) {
  const params = new URLSearchParams();
  if (categoria) params.set('categoria', categoria);
  if (actualId) params.set('actualId', actualId);

  const query = params.toString();
  const res = await fetch(`${API_BASE}/api/tracks/estado${query ? `?${query}` : ''}`, {
    credentials: 'include',
  });
  if (!res.ok) throw new Error(await parseError(res));
  return res.json();
}

export async function votarTrack(trackId, tipo, categoria, actualId) {
  const params = new URLSearchParams();
  if (categoria) params.set('categoria', categoria);
  if (actualId) params.set('actualId', actualId);

  const query = params.toString();
  const res = await fetch(
    `${API_BASE}/api/tracks/${encodeURIComponent(trackId)}/voto${query ? `?${query}` : ''}`,
    {
      method: 'POST',
      credentials: 'include',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ tipo }),
    }
  );
  if (!res.ok) throw new Error(await parseError(res));
  return res.json();
}

export async function agregarTrack({ urlYoutube, categoria, etiqueta }) {
  const res = await fetch(`${API_BASE}/api/tracks`, {
    method: 'POST',
    credentials: 'include',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ urlYoutube, categoria, etiqueta }),
  });
  if (!res.ok) throw new Error(await parseError(res));
  return res.json();
}

export async function descubrirVideos(categoria, consulta, actualId, rotarIds) {
  const params = new URLSearchParams();
  if (categoria) params.set('categoria', categoria);
  if (consulta && consulta.trim()) params.set('consulta', consulta.trim());
  if (actualId) params.set('actualId', actualId);
  if (rotarIds) params.set('rotarIds', rotarIds);

  const query = params.toString();
  const res = await fetch(`${API_BASE}/api/tracks/descubrir${query ? `?${query}` : ''}`, {
    method: 'POST',
    credentials: 'include',
  });
  if (!res.ok) throw new Error(await parseError(res));
  return res.json();
}

export async function sincronizarLikesYoutube(actualId) {
  const params = new URLSearchParams();
  if (actualId) params.set('actualId', actualId);
  const query = params.toString();
  const res = await fetch(
    `${API_BASE}/api/tracks/sincronizar-youtube${query ? `?${query}` : ''}`,
    {
      method: 'POST',
      credentials: 'include',
    }
  );
  if (!res.ok) throw new Error(await parseError(res));
  return res.json();
}

export async function registrarEscucha(trackId, segundos, completa = false) {
  const res = await fetch(`${API_BASE}/api/tracks/${encodeURIComponent(trackId)}/escucha`, {
    method: 'POST',
    credentials: 'include',
    keepalive: true,
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      segundos: Math.max(1, Math.min(120, Math.round(segundos))),
      completa: Boolean(completa),
    }),
  });
  if (!res.ok) return null;
  return res.json();
}

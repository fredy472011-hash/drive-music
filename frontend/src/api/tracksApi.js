const API_BASE = import.meta.env.VITE_API_URL || '';

async function parseError(response) {
  try {
    const data = await response.json();
    return data.detail || data.title || 'Error en el servidor';
  } catch {
    return `Error HTTP ${response.status}`;
  }
}

export async function obtenerEstado(categoria, actualId) {
  const params = new URLSearchParams();
  if (categoria) params.set('categoria', categoria);
  if (actualId) params.set('actualId', actualId);

  const query = params.toString();
  const res = await fetch(`${API_BASE}/api/tracks/estado${query ? `?${query}` : ''}`);
  if (!res.ok) throw new Error(await parseError(res));
  return res.json();
}

export async function votarTrack(trackId, tipo, categoria) {
  const params = new URLSearchParams();
  if (categoria) params.set('categoria', categoria);

  const query = params.toString();
  const res = await fetch(
    `${API_BASE}/api/tracks/${encodeURIComponent(trackId)}/voto${query ? `?${query}` : ''}`,
    {
      method: 'POST',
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
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ urlYoutube, categoria, etiqueta }),
  });
  if (!res.ok) throw new Error(await parseError(res));
  return res.json();
}

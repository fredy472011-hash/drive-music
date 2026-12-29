export const API_BASE = import.meta.env.VITE_API_URL || '';

const AUTH_TOKEN_KEY = 'drivemusic_token_v1';

export function obtenerTokenAuth() {
  try {
    return window.localStorage.getItem(AUTH_TOKEN_KEY) || '';
  } catch {
    return '';
  }
}

export function guardarTokenAuth(token) {
  try {
    if (token) {
      window.localStorage.setItem(AUTH_TOKEN_KEY, token);
    } else {
      window.localStorage.removeItem(AUTH_TOKEN_KEY);
    }
  } catch {
    // Ignorar si localStorage no está disponible
  }
}

export function limpiarTokenAuth() {
  try {
    window.localStorage.removeItem(AUTH_TOKEN_KEY);
  } catch {
    // Ignorar si localStorage no está disponible
  }
}

function headersConAuth(extra = {}) {
  const token = obtenerTokenAuth();
  return token ? { ...extra, Authorization: `Bearer ${token}` } : { ...extra };
}

async function parseError(response) {
  try {
    const data = await response.json();
    return data.detail || data.title || 'Error en el servidor';
  } catch {
    return `Error HTTP ${response.status}`;
  }
}

export async function obtenerAuthStatus() {
  const res = await fetch(`${API_BASE}/api/auth/me`, {
    credentials: 'include',
    headers: headersConAuth(),
  });
  if (!res.ok) throw new Error(await parseError(res));
  const data = await res.json();
  if (data?.autenticado && data?.token) {
    guardarTokenAuth(data.token);
  } else if (data?.autenticado === false) {
    limpiarTokenAuth();
  }
  return data;
}

export async function iniciarSesion({ usuario, contrasenha }) {
  const res = await fetch(`${API_BASE}/api/auth/login`, {
    method: 'POST',
    credentials: 'include',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ usuario, contrasenha }),
  });
  if (!res.ok) throw new Error(await parseError(res));
  const data = await res.json();
  if (data?.token) {
    guardarTokenAuth(data.token);
  }
  return data;
}

export async function registrarCuenta({ nombre, usuario, email, contrasenha, repetir }) {
  const res = await fetch(`${API_BASE}/api/auth/registro`, {
    method: 'POST',
    credentials: 'include',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ nombre, usuario, email, contrasenha, repetir }),
  });
  if (!res.ok) throw new Error(await parseError(res));
  return res.json();
}

export async function cerrarSesion() {
  try {
    await fetch(`${API_BASE}/api/auth/logout`, {
      method: 'POST',
      credentials: 'include',
      headers: headersConAuth(),
    });
  } catch {
    // Ignorar errores de red al cerrar sesión
  } finally {
    limpiarTokenAuth();
  }
}

export async function obtenerEstado(categoria, actualId, sintonia) {
  const params = new URLSearchParams();
  if (categoria) params.set('categoria', categoria);
  if (actualId) params.set('actualId', actualId);
  if (sintonia) params.set('sintonia', sintonia);

  const query = params.toString();
  const res = await fetch(`${API_BASE}/api/tracks/estado${query ? `?${query}` : ''}`, {
    credentials: 'include',
    headers: headersConAuth(),
  });
  if (!res.ok) throw new Error(await parseError(res));
  return res.json();
}

export async function votarTrack(trackId, tipo, categoria, actualId, sintonia) {
  const params = new URLSearchParams();
  if (categoria) params.set('categoria', categoria);
  if (actualId) params.set('actualId', actualId);
  if (sintonia) params.set('sintonia', sintonia);

  const query = params.toString();
  const res = await fetch(
    `${API_BASE}/api/tracks/${encodeURIComponent(trackId)}/voto${query ? `?${query}` : ''}`,
    {
      method: 'POST',
      credentials: 'include',
      headers: headersConAuth({ 'Content-Type': 'application/json' }),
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
    headers: headersConAuth({ 'Content-Type': 'application/json' }),
    body: JSON.stringify({ urlYoutube, categoria, etiqueta }),
  });
  if (!res.ok) throw new Error(await parseError(res));
  return res.json();
}

export async function descubrirVideos(categoria, consulta, actualId, rotarIds, sintonia) {
  const params = new URLSearchParams();
  if (categoria) params.set('categoria', categoria);
  if (consulta && consulta.trim()) params.set('consulta', consulta.trim());
  if (actualId) params.set('actualId', actualId);
  if (rotarIds) params.set('rotarIds', rotarIds);
  if (sintonia) params.set('sintonia', sintonia);

  const query = params.toString();
  const res = await fetch(`${API_BASE}/api/tracks/descubrir${query ? `?${query}` : ''}`, {
    method: 'POST',
    credentials: 'include',
    headers: headersConAuth(),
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
      headers: headersConAuth(),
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
    headers: headersConAuth({ 'Content-Type': 'application/json' }),
    body: JSON.stringify({
      segundos: Math.max(1, Math.min(120, Math.round(segundos))),
      completa: Boolean(completa),
    }),
  });
  if (!res.ok) return null;
  return res.json();
}

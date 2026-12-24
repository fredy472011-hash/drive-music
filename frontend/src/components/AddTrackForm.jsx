import { useState } from 'react';

export default function AddTrackForm({ onAgregar }) {
  const [abierto, setAbierto] = useState(false);
  const [urlYoutube, setUrlYoutube] = useState('');
  const [categoria, setCategoria] = useState('AUTOS');
  const [etiqueta, setEtiqueta] = useState('');
  const [enviando, setEnviando] = useState(false);
  const [error, setError] = useState('');

  async function manejarSubmit(e) {
    e.preventDefault();
    if (!urlYoutube.trim()) return;

    setEnviando(true);
    setError('');
    try {
      await onAgregar({ urlYoutube, categoria, etiqueta });
      setUrlYoutube('');
      setEtiqueta('');
      setAbierto(false);
    } catch (err) {
      setError(err.message || 'No se pudo agregar el video');
    } finally {
      setEnviando(false);
    }
  }

  if (!abierto) {
    return (
      <button type="button" className="btn-secondary" onClick={() => setAbierto(true)}>
        + Agregar video de YouTube
      </button>
    );
  }

  return (
    <form className="add-form" onSubmit={manejarSubmit}>
      <div className="add-form-header">
        <strong>Sumar video a tu catálogo</strong>
        <button type="button" className="btn-ghost" onClick={() => setAbierto(false)}>
          Cerrar
        </button>
      </div>

      <input
        type="text"
        placeholder="Pegá enlace o ID de YouTube (ej. https://youtu.be/...)"
        value={urlYoutube}
        onChange={(e) => setUrlYoutube(e.target.value)}
        required
      />

      <div className="add-form-row">
        <select value={categoria} onChange={(e) => setCategoria(e.target.value)}>
          <option value="AUTOS">Autos</option>
          <option value="MUSICA">Música</option>
          <option value="AUTOSUPERACION">Autosuperación</option>
        </select>

        <input
          type="text"
          placeholder="Etiqueta corta (opcional)"
          value={etiqueta}
          onChange={(e) => setEtiqueta(e.target.value)}
          maxLength={32}
        />

        <button type="submit" className="btn-primary" disabled={enviando}>
          {enviando ? 'Guardando...' : 'Agregar'}
        </button>
      </div>

      {error ? <p className="form-error">{error}</p> : null}
    </form>
  );
}

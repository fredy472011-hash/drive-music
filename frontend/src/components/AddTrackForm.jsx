import { useState } from 'react';

export default function AddTrackForm({ onAgregar, onCerrar }) {
  const [urlYoutube, setUrlYoutube] = useState('');
  const [categoria, setCategoria] = useState('');
  const [etiqueta, setEtiqueta] = useState('');
  const [enviando, setEnviando] = useState(false);
  const [error, setError] = useState('');

  async function manejarSubmit(e) {
    e.preventDefault();
    if (!urlYoutube.trim()) return;

    setEnviando(true);
    setError('');
    try {
      await onAgregar({ urlYoutube, categoria: categoria || null, etiqueta });
      setUrlYoutube('');
      setEtiqueta('');
      if (onCerrar) onCerrar();
    } catch (err) {
      setError(err.message || 'No se pudo agregar el tema');
    } finally {
      setEnviando(false);
    }
  }

  return (
    <form className="add-form" onSubmit={manejarSubmit}>
      <div className="add-form-header">
        <strong>Agregar canción de YouTube</strong>
        {onCerrar ? (
          <button type="button" className="btn-ghost" onClick={onCerrar}>
            Cerrar
          </button>
        ) : null}
      </div>

      <input
        type="text"
        placeholder="Pegá el enlace o ID de YouTube (ej. https://youtu.be/...)"
        value={urlYoutube}
        onChange={(e) => setUrlYoutube(e.target.value)}
        required
      />

      <div className="add-form-row">
        <select value={categoria} onChange={(e) => setCategoria(e.target.value)}>
          <option value="">Detectar género automático</option>
          <option value="POP">Pop</option>
          <option value="MIX_URBANO">Mix / Urbano</option>
          <option value="SYNTH_PHONK">Synthwave</option>
          <option value="DRIFT_PHONK">Drift Phonk</option>
          <option value="PHONK_HOUSE">Phonk House</option>
          <option value="DARK_PHONK">Dark Phonk</option>
        </select>

        <input
          type="text"
          placeholder="Etiqueta (opcional)"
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

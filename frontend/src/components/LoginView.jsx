import { useState } from 'react';
import { iniciarSesion, registrarCuenta } from '../api/tracksApi';
import BrandLogo from './BrandLogo';

export default function LoginView({
  onLoginExitoso,
  mensajeInicial = '',
  oauthHabilitado = false,
  apiBase = '',
}) {
  const [modo, setModo] = useState('login');
  const [usuario, setUsuario] = useState('');
  const [contrasenha, setContrasenha] = useState('');
  const [mostrarClave, setMostrarClave] = useState(false);

  const [nombre, setNombre] = useState('');
  const [regUsuario, setRegUsuario] = useState('');
  const [email, setEmail] = useState('');
  const [regContrasenha, setRegContrasenha] = useState('');
  const [repetir, setRepetir] = useState('');

  const [enviando, setEnviando] = useState(false);
  const [error, setError] = useState('');
  const [exito, setExito] = useState(mensajeInicial);

  function cambiarModo(nuevoModo) {
    setModo(nuevoModo);
    setError('');
    setExito('');
    setMostrarClave(false);
  }

  async function manejarSubmitLogin(e) {
    e.preventDefault();
    if (enviando) return;
    setError('');
    setExito('');
    setEnviando(true);
    try {
      const data = await iniciarSesion({
        usuario: usuario.trim(),
        contrasenha,
      });
      onLoginExitoso?.(data);
    } catch (err) {
      setError(err.message || 'No se pudo iniciar sesión.');
    } finally {
      setEnviando(false);
    }
  }

  async function manejarSubmitRegistro(e) {
    e.preventDefault();
    if (enviando) return;
    setError('');
    setExito('');
    setEnviando(true);
    try {
      await registrarCuenta({
        nombre: nombre.trim(),
        usuario: regUsuario.trim(),
        email: email.trim(),
        contrasenha: regContrasenha,
        repetir,
      });
      const usuarioCreado = regUsuario.trim();
      setModo('login');
      setUsuario(usuarioCreado);
      setContrasenha('');
      setRegContrasenha('');
      setRepetir('');
      setMostrarClave(false);
      setExito('¡Cuenta creada! Ya podés ingresar.');
    } catch (err) {
      setError(err.message || 'No se pudo crear la cuenta.');
    } finally {
      setEnviando(false);
    }
  }

  return (
    <div className="infinix-auth-page">
      <div className={`infinix-auth-card ${modo === 'registro' ? 'infinix-auth-card--wide' : ''}`}>
        <div className="infinix-auth-head">
          <BrandLogo className="infinix-auth-logo" />
          <h1>{modo === 'login' ? 'Drive Music' : 'Crear cuenta'}</h1>
          <p className="infinix-auth-sub">
            {modo === 'login'
              ? 'Tu radio inteligente · Ingresá para escuchar tus recomendaciones'
              : 'Drive Music · Creá tu perfil musical propio'}
          </p>
        </div>

        {exito ? (
          <div className="infinix-auth-ok" role="status">
            {exito}
          </div>
        ) : null}
        {error ? (
          <div className="infinix-auth-error" role="alert">
            {error}
          </div>
        ) : null}

        {modo === 'login' ? (
          <form onSubmit={manejarSubmitLogin}>
            <div className="infinix-field">
              <label htmlFor="login-usuario">Usuario o email</label>
              <input
                id="login-usuario"
                type="text"
                autoComplete="username"
                placeholder="Ej. fcanete"
                value={usuario}
                onChange={(e) => setUsuario(e.target.value)}
                required
              />
            </div>

            <div className="infinix-field">
              <label htmlFor="login-clave">Contraseña</label>
              <div className="infinix-pass-wrap">
                <input
                  id="login-clave"
                  type={mostrarClave ? 'text' : 'password'}
                  autoComplete="current-password"
                  placeholder="Tu contraseña"
                  value={contrasenha}
                  onChange={(e) => setContrasenha(e.target.value)}
                  required
                />
                <button
                  type="button"
                  className="infinix-pass-toggle"
                  onClick={() => setMostrarClave((v) => !v)}
                  aria-label={mostrarClave ? 'Ocultar contraseña' : 'Ver contraseña'}
                >
                  {mostrarClave ? 'Ocultar' : 'Ver'}
                </button>
              </div>
            </div>

            <button
              type="submit"
              className="btn-spotify infinix-auth-submit"
              disabled={enviando}
            >
              {enviando ? 'Ingresando...' : 'Ingresar'}
            </button>

            {oauthHabilitado ? (
              <a
                className="infinix-auth-oauth"
                href={`${apiBase}/oauth2/authorization/google`}
              >
                Continuar con Google / YouTube
              </a>
            ) : null}

            <p className="infinix-auth-bottom">
              ¿No tenés cuenta?{' '}
              <button
                type="button"
                className="infinix-auth-link"
                onClick={() => cambiarModo('registro')}
              >
                Registrate
              </button>
            </p>
          </form>
        ) : (
          <form onSubmit={manejarSubmitRegistro}>
            <div className="infinix-reg-grid">
              <div className="infinix-field">
                <label htmlFor="reg-nombre">Nombre</label>
                <input
                  id="reg-nombre"
                  type="text"
                  autoComplete="name"
                  placeholder="Tu nombre"
                  value={nombre}
                  onChange={(e) => setNombre(e.target.value)}
                  required
                />
              </div>

              <div className="infinix-field">
                <label htmlFor="reg-usuario">
                  Usuario <span className="infinix-opt">(letras y números)</span>
                </label>
                <input
                  id="reg-usuario"
                  type="text"
                  autoComplete="username"
                  placeholder="Ej. fcanete"
                  value={regUsuario}
                  onChange={(e) => setRegUsuario(e.target.value)}
                  required
                />
              </div>

              <div className="infinix-field infinix-reg-full">
                <label htmlFor="reg-email">
                  Email <span className="infinix-opt">(opcional)</span>
                </label>
                <input
                  id="reg-email"
                  type="email"
                  autoComplete="email"
                  placeholder="nombre@correo.com"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                />
              </div>

              <div className="infinix-field">
                <label htmlFor="reg-clave">
                  Contraseña <span className="infinix-opt">(mínimo 6)</span>
                </label>
                <input
                  id="reg-clave"
                  type="password"
                  autoComplete="new-password"
                  placeholder="••••••"
                  value={regContrasenha}
                  onChange={(e) => setRegContrasenha(e.target.value)}
                  required
                />
              </div>

              <div className="infinix-field">
                <label htmlFor="reg-repetir">Repetir contraseña</label>
                <input
                  id="reg-repetir"
                  type="password"
                  autoComplete="new-password"
                  placeholder="••••••"
                  value={repetir}
                  onChange={(e) => setRepetir(e.target.value)}
                  required
                />
              </div>
            </div>

            <button
              type="submit"
              className="btn-spotify infinix-auth-submit"
              disabled={enviando}
            >
              {enviando ? 'Creando cuenta...' : 'Registrarme'}
            </button>

            <p className="infinix-auth-bottom">
              ¿Ya tenés cuenta?{' '}
              <button
                type="button"
                className="infinix-auth-link"
                onClick={() => cambiarModo('login')}
              >
                Ingresá
              </button>
            </p>
          </form>
        )}
      </div>

      <p className="infinix-auth-credit">Hecho por FC · Contraseñas encriptadas con BCrypt</p>
    </div>
  );
}

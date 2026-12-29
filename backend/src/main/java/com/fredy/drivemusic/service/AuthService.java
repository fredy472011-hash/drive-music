package com.fredy.drivemusic.service;

import com.fredy.drivemusic.entity.UsuarioEntity;
import com.fredy.drivemusic.entity.UsuarioPerfilEntity;
import com.fredy.drivemusic.model.Categoria;
import com.fredy.drivemusic.model.RegistroRequest;
import com.fredy.drivemusic.repository.UsuarioPerfilRepository;
import com.fredy.drivemusic.repository.UsuarioRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class AuthService {

    private static final long DURACION_TOKEN_SEGUNDOS = 30L * 24 * 60 * 60;
    private static final Pattern PATRON_USUARIO = Pattern.compile("^[A-Za-z0-9]+$");

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(10);
    private final UsuarioRepository usuarioRepository;
    private final UsuarioPerfilRepository usuarioPerfilRepository;
    private final JdbcTemplate jdbcTemplate;
    private final byte[] hmacKey;

    public AuthService(
            UsuarioRepository usuarioRepository,
            UsuarioPerfilRepository usuarioPerfilRepository,
            JdbcTemplate jdbcTemplate,
            @Value("${app.auth.token-secret:}") String tokenSecret,
            @Value("${spring.datasource.url:}") String dbUrl,
            @Value("${spring.datasource.password:}") String dbPass) {
        this.usuarioRepository = usuarioRepository;
        this.usuarioPerfilRepository = usuarioPerfilRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.hmacKey = derivarClaveHmac(tokenSecret, dbUrl, dbPass);
    }

    @PostConstruct
    @Transactional
    public void inicializarUsuariosYMigrarLocal() {
        if (!usuarioRepository.existsByUsuarioIgnoreCase("fcanete")) {
            usuarioRepository.save(new UsuarioEntity(
                    "fcanete",
                    "Fredy Cañete",
                    "fcanete@drivemusic.app",
                    encoder.encode("admin123"),
                    "ADMIN",
                    true
            ));
        }

        UsuarioPerfilEntity perfilFcanete = usuarioPerfilRepository.findById("fcanete").orElse(null);
        boolean recienCreado = perfilFcanete == null;
        if (recienCreado) {
            perfilFcanete = new UsuarioPerfilEntity("fcanete", "Fredy Cañete", "fcanete@drivemusic.app", "");
        }

        Optional<UsuarioPerfilEntity> perfilLocalOpt = usuarioPerfilRepository.findById(CatalogoService.USUARIO_LOCAL_ID);
        if (perfilLocalOpt.isPresent()) {
            UsuarioPerfilEntity perfilLocal = perfilLocalOpt.get();
            if ((recienCreado || todasAfinidadesCero(perfilFcanete)) && tieneAlgunaAfinidadPositiva(perfilLocal)) {
                for (Categoria c : Categoria.values()) {
                    int delta = perfilLocal.obtenerAfinidad(c) - perfilFcanete.obtenerAfinidad(c);
                    if (delta != 0) {
                        perfilFcanete.ajustarAfinidad(c, delta);
                    }
                }
            }
        }
        usuarioPerfilRepository.save(perfilFcanete);

        // Migración idempotente de interacciones y tiempos de escucha previos ('local' -> 'fcanete')
        ejecutarSqlSeguro("""
                DELETE FROM interacciones
                WHERE usuario_id = 'local'
                  AND tipo = 'LIKE'
                  AND track_id IN (
                      SELECT track_id FROM interacciones WHERE usuario_id = 'fcanete' AND tipo = 'LIKE'
                  )
                """);
        ejecutarSqlSeguro("UPDATE interacciones SET usuario_id = 'fcanete' WHERE usuario_id = 'local'");

        ejecutarSqlSeguro("""
                UPDATE tiempos_escucha
                SET usuario_id = 'fcanete'
                WHERE usuario_id = 'local'
                  AND track_id NOT IN (
                      SELECT track_id FROM tiempos_escucha WHERE usuario_id = 'fcanete'
                  )
                """);
        ejecutarSqlSeguro("DELETE FROM tiempos_escucha WHERE usuario_id = 'local'");
    }

    @Transactional
    public UsuarioEntity autenticar(String usuarioOEmail, String contrasenha) {
        // Misma validación defensiva que LoginServlet: campos vacíos se informan directo
        if (usuarioOEmail == null || usuarioOEmail.isBlank() || contrasenha == null || contrasenha.isBlank()) {
            throw new IllegalArgumentException("Escribí tu usuario (o email) y la contraseña.");
        }

        String limpio = usuarioOEmail.trim();
        Optional<UsuarioEntity> encontrado = usuarioRepository.findByUsuarioIgnoreCase(limpio);
        if (encontrado.isEmpty()) {
            encontrado = usuarioRepository.findByEmailIgnoreCase(limpio);
        }

        // Mensaje anti-enumeración idéntico al de LoginServlet: no revelar si falló usuario, estado o clave
        if (encontrado.isEmpty()) {
            throw new IllegalArgumentException("Los datos no son correctos.");
        }
        UsuarioEntity usuario = encontrado.get();
        if (!usuario.isActivo() || !encoder.matches(contrasenha, usuario.getContrasenha())) {
            throw new IllegalArgumentException("Los datos no son correctos.");
        }

        asegurarPerfilUsuario(usuario);
        return usuario;
    }

    @Transactional
    public UsuarioEntity registrar(RegistroRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("Falta completar: nombre.");
        }

        String nombreLimpio = req.nombre() == null ? "" : req.nombre().trim();
        if (nombreLimpio.isEmpty() || nombreLimpio.length() > 80) {
            throw new IllegalArgumentException("Falta completar: nombre.");
        }

        String usuarioLimpio = req.usuario() == null ? "" : req.usuario().trim();
        if (usuarioLimpio.length() < 3 || usuarioLimpio.length() > 40 || !PATRON_USUARIO.matcher(usuarioLimpio).matches()) {
            throw new IllegalArgumentException("El usuario solo puede tener letras y números, sin espacios.");
        }

        String usuarioNorm = usuarioLimpio.toLowerCase(Locale.ROOT);
        if (CatalogoService.USUARIO_LOCAL_ID.equals(usuarioNorm)) {
            throw new IllegalArgumentException("Ese usuario ya existe. Elegí otro.");
        }

        String emailLimpio = req.email() == null ? "" : req.email().trim().toLowerCase(Locale.ROOT);
        if (!emailLimpio.isEmpty()) {
            if (emailLimpio.length() > 120 || !emailLimpio.contains("@")) {
                throw new IllegalArgumentException("El email debe tener @.");
            }
        }

        String clave = req.contrasenha() == null ? "" : req.contrasenha();
        String repetir = req.repetir() == null ? "" : req.repetir();
        if (clave.length() < 6) {
            throw new IllegalArgumentException("La contraseña debe tener al menos 6 caracteres.");
        }
        if (!clave.equals(repetir)) {
            throw new IllegalArgumentException("Las dos contraseñas no son iguales.");
        }

        if (usuarioRepository.existsByUsuarioIgnoreCase(usuarioNorm)) {
            throw new IllegalArgumentException("Ese usuario ya existe. Elegí otro.");
        }
        if (!emailLimpio.isEmpty() && usuarioRepository.existsByEmailIgnoreCase(emailLimpio)) {
            throw new IllegalArgumentException("Ya hay una cuenta con ese email.");
        }

        String hash = encoder.encode(clave);
        UsuarioEntity nuevo = usuarioRepository.save(new UsuarioEntity(
                usuarioNorm,
                nombreLimpio,
                emailLimpio,
                hash,
                "USUARIO",
                true
        ));
        asegurarPerfilUsuario(nuevo);
        return nuevo;
    }

    @Transactional(readOnly = true)
    public Optional<UsuarioEntity> buscarPorUsuario(String usuario) {
        if (usuario == null || usuario.isBlank()) {
            return Optional.empty();
        }
        return usuarioRepository.findByUsuarioIgnoreCase(usuario.trim())
                .filter(UsuarioEntity::isActivo);
    }

    public String generarToken(UsuarioEntity u) {
        long exp = Instant.now().getEpochSecond() + DURACION_TOKEN_SEGUNDOS;
        String payload = u.getUsuario() + "|" + exp;
        String payloadB64 = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        byte[] firma = firmarHmac(payloadB64);
        String firmaB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(firma);
        return payloadB64 + "." + firmaB64;
    }

    @Transactional(readOnly = true)
    public Optional<UsuarioEntity> validarToken(String tokenOBearer) {
        if (tokenOBearer == null || tokenOBearer.isBlank()) {
            return Optional.empty();
        }
        String token = tokenOBearer.trim();
        if (token.regionMatches(true, 0, "Bearer ", 0, 7)) {
            token = token.substring(7).trim();
        }
        int punto = token.indexOf('.');
        if (punto <= 0 || punto >= token.length() - 1 || token.indexOf('.', punto + 1) != -1) {
            return Optional.empty();
        }

        String payloadB64 = token.substring(0, punto);
        String firmaB64 = token.substring(punto + 1);
        byte[] firmaRecibida;
        byte[] payloadBytes;
        try {
            firmaRecibida = Base64.getUrlDecoder().decode(firmaB64);
            payloadBytes = Base64.getUrlDecoder().decode(payloadB64);
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }

        byte[] firmaEsperada = firmarHmac(payloadB64);
        if (!MessageDigest.isEqual(firmaEsperada, firmaRecibida)) {
            return Optional.empty();
        }

        String payload = new String(payloadBytes, StandardCharsets.UTF_8);
        int sep = payload.lastIndexOf('|');
        if (sep <= 0 || sep >= payload.length() - 1) {
            return Optional.empty();
        }

        String usuario = payload.substring(0, sep);
        long exp;
        try {
            exp = Long.parseLong(payload.substring(sep + 1));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
        if (Instant.now().getEpochSecond() > exp) {
            return Optional.empty();
        }

        return usuarioRepository.findByUsuarioIgnoreCase(usuario)
                .filter(UsuarioEntity::isActivo);
    }

    private void asegurarPerfilUsuario(UsuarioEntity usuario) {
        if (!usuarioPerfilRepository.existsById(usuario.getUsuario())) {
            String email = usuario.getEmail() == null ? "" : usuario.getEmail();
            usuarioPerfilRepository.save(new UsuarioPerfilEntity(
                    usuario.getUsuario(),
                    usuario.getNombre(),
                    email,
                    ""
            ));
        }
    }

    private boolean todasAfinidadesCero(UsuarioPerfilEntity perfil) {
        for (Categoria c : Categoria.values()) {
            if (perfil.obtenerAfinidad(c) != 0) {
                return false;
            }
        }
        return true;
    }

    private boolean tieneAlgunaAfinidadPositiva(UsuarioPerfilEntity perfil) {
        for (Categoria c : Categoria.values()) {
            if (perfil.obtenerAfinidad(c) > 0) {
                return true;
            }
        }
        return false;
    }

    private void ejecutarSqlSeguro(String sql) {
        try {
            jdbcTemplate.execute(sql);
        } catch (Exception ignored) {
            // Ignorar si la tabla o fila aún no existe o difiere entre H2 y PostgreSQL
        }
    }

    private byte[] derivarClaveHmac(String tokenSecret, String dbUrl, String dbPass) {
        String semilla = (tokenSecret != null && !tokenSecret.isBlank())
                ? tokenSecret.trim()
                : ((dbUrl != null ? dbUrl : "") + ":" + (dbPass != null ? dbPass : "") + ":drivemusic-hmac-v1");
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(semilla.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("No se pudo inicializar SHA-256 para tokens", ex);
        }
    }

    private byte[] firmarHmac(String payloadB64) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacKey, "HmacSHA256"));
            return mac.doFinal(payloadB64.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("No se pudo firmar el token HMAC-SHA256", ex);
        }
    }
}

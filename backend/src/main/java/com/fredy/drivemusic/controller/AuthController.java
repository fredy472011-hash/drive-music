package com.fredy.drivemusic.controller;

import com.fredy.drivemusic.entity.UsuarioEntity;
import com.fredy.drivemusic.model.AuthStatusDto;
import com.fredy.drivemusic.model.LoginRequest;
import com.fredy.drivemusic.model.RegistroRequest;
import com.fredy.drivemusic.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final boolean oauthHabilitado;

    public AuthController(
            AuthService authService,
            ObjectProvider<ClientRegistrationRepository> clients) {
        this.authService = authService;
        this.oauthHabilitado = clients.getIfAvailable() != null;
    }

    @PostMapping("/login")
    public AuthStatusDto login(@RequestBody LoginRequest req, HttpServletRequest httpReq) {
        UsuarioEntity u = authService.autenticar(
                req != null ? req.usuario() : null,
                req != null ? req.contrasenha() : null
        );

        HttpSession vieja = httpReq.getSession(false);
        if (vieja != null) {
            vieja.invalidate();
        }
        HttpSession sesion = httpReq.getSession(true);
        sesion.setAttribute("usuario", u.getUsuario());
        sesion.setAttribute("rol", u.getRol());

        String token = authService.generarToken(u);
        return aAuthStatusDto(u, token);
    }

    @PostMapping("/registro")
    public ResponseEntity<Map<String, String>> registro(@RequestBody RegistroRequest req) {
        UsuarioEntity creado = authService.registrar(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "usuario", creado.getUsuario(),
                "mensaje", "¡Cuenta creada! Ya podés ingresar."
        ));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest httpReq) {
        HttpSession sesion = httpReq.getSession(false);
        if (sesion != null) {
            sesion.invalidate();
        }
        SecurityContextHolder.clearContext();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public AuthStatusDto me(HttpServletRequest httpReq, Authentication authentication) {
        Optional<UsuarioEntity> porBearer = resolverPorBearer(httpReq);
        if (porBearer.isPresent()) {
            UsuarioEntity u = porBearer.get();
            return aAuthStatusDto(u, authService.generarToken(u));
        }

        Optional<UsuarioEntity> porSesion = resolverPorSesion(httpReq);
        if (porSesion.isPresent()) {
            UsuarioEntity u = porSesion.get();
            return aAuthStatusDto(u, authService.generarToken(u));
        }

        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof OAuth2User user) {
            return new AuthStatusDto(
                    true,
                    oauthHabilitado,
                    "google:" + user.getName(),
                    nuloVacio(user.getAttribute("name"), "Usuario Google"),
                    nuloVacio(user.getAttribute("email"), ""),
                    nuloVacio(user.getAttribute("picture"), ""),
                    "USUARIO",
                    ""
            );
        }

        return new AuthStatusDto(
                false,
                oauthHabilitado,
                "",
                "",
                "",
                "",
                "",
                ""
        );
    }

    public String exigirUsuarioId(HttpServletRequest httpReq, Authentication authentication) {
        Optional<UsuarioEntity> porBearer = resolverPorBearer(httpReq);
        if (porBearer.isPresent()) {
            return porBearer.get().getUsuario();
        }

        Optional<UsuarioEntity> porSesion = resolverPorSesion(httpReq);
        if (porSesion.isPresent()) {
            return porSesion.get().getUsuario();
        }

        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof OAuth2User user) {
            return "google:" + user.getName();
        }

        throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Iniciá sesión para escuchar tu radio personalizada"
        );
    }

    private Optional<UsuarioEntity> resolverPorBearer(HttpServletRequest httpReq) {
        if (httpReq == null) {
            return Optional.empty();
        }
        String authHeader = httpReq.getHeader(HttpHeaders.AUTHORIZATION);
        return authService.validarToken(authHeader);
    }

    private Optional<UsuarioEntity> resolverPorSesion(HttpServletRequest httpReq) {
        if (httpReq == null) {
            return Optional.empty();
        }
        HttpSession sesion = httpReq.getSession(false);
        if (sesion == null) {
            return Optional.empty();
        }
        Object usuarioAttr = sesion.getAttribute("usuario");
        if (usuarioAttr instanceof String usuarioSesion) {
            return authService.buscarPorUsuario(usuarioSesion);
        }
        return Optional.empty();
    }

    private AuthStatusDto aAuthStatusDto(UsuarioEntity u, String token) {
        return new AuthStatusDto(
                true,
                oauthHabilitado,
                u.getUsuario(),
                u.getNombre(),
                nuloVacio(u.getEmail(), ""),
                "",
                u.getRol(),
                token
        );
    }

    private String nuloVacio(String valor, String fallback) {
        return valor == null ? fallback : valor;
    }
}

package com.fredy.drivemusic.controller;

import com.fredy.drivemusic.model.AuthStatusDto;
import com.fredy.drivemusic.service.CatalogoService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final boolean oauthHabilitado;

    public AuthController(ObjectProvider<ClientRegistrationRepository> clients) {
        this.oauthHabilitado = clients.getIfAvailable() != null;
    }

    @GetMapping("/me")
    public AuthStatusDto me(Authentication authentication) {
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof OAuth2User user) {
            return new AuthStatusDto(
                    true,
                    oauthHabilitado,
                    "google:" + user.getName(),
                    nuloVacio(user.getAttribute("name"), "Usuario Google"),
                    nuloVacio(user.getAttribute("email"), ""),
                    nuloVacio(user.getAttribute("picture"), "")
            );
        }

        return new AuthStatusDto(
                false,
                oauthHabilitado,
                CatalogoService.USUARIO_LOCAL_ID,
                "Fredy (Local)",
                "",
                ""
        );
    }

    public static String resolverUsuarioId(Authentication authentication) {
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof OAuth2User user) {
            return "google:" + user.getName();
        }
        return CatalogoService.USUARIO_LOCAL_ID;
    }

    private String nuloVacio(String valor, String fallback) {
        return valor == null ? fallback : valor;
    }
}

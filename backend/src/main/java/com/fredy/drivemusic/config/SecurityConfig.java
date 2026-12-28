package com.fredy.drivemusic.config;

import com.fredy.drivemusic.service.CatalogoService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    @Bean
    @ConditionalOnExpression(
            "!'${app.oauth.google-client-id:}'.isEmpty() && !'${app.oauth.google-client-secret:}'.isEmpty()"
    )
    public ClientRegistrationRepository clientRegistrationRepository(
            @Value("${app.oauth.google-client-id}") String clientId,
            @Value("${app.oauth.google-client-secret}") String clientSecret) {
        ClientRegistration google = CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId(clientId)
                .clientSecret(clientSecret)
                .scope("openid", "profile", "email", "https://www.googleapis.com/auth/youtube.readonly")
                .build();
        return new InMemoryClientRegistrationRepository(google);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ObjectProvider<ClientRegistrationRepository> clients,
            CatalogoService catalogoService,
            @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) throws Exception {

        http
                .cors(Customizer.withDefaults())
                // La app funciona como API consumida por el SPA React y usa sesiones OAuth cuando se activa Google
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/**", "/oauth2/**", "/login/**", "/error").permitAll()
                        .anyRequest().permitAll()
                )
                .logout(logout -> logout
                        .logoutUrl("/api/auth/logout")
                        .logoutSuccessHandler((req, res, auth) -> res.setStatus(204))
                );

        if (clients.getIfAvailable() != null) {
            http.oauth2Login(oauth -> oauth
                    .successHandler((request, response, authentication) -> {
                        if (authentication.getPrincipal() instanceof OAuth2User user) {
                            String id = "google:" + user.getName();
                            String nombre = user.getAttribute("name");
                            String email = user.getAttribute("email");
                            String picture = user.getAttribute("picture");
                            catalogoService.sincronizarPerfilOAuth(
                                    id,
                                    nombre != null ? nombre : "Usuario Google",
                                    email != null ? email : "",
                                    picture != null ? picture : ""
                            );
                        }
                        response.sendRedirect(frontendUrl);
                    })
            );
        }

        return http.build();
    }
}

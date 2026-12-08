package com.security.config;

import com.security.auth.LoginService;
import com.security.auth.SessionTokenFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, LoginService loginService,
                                    SecurityAccessDeniedHandler deniedHandler) throws Exception {
        http
            .cors(Customizer.withDefaults())
            .csrf(csrf -> csrf.disable())   // tokens travel in a header, not a cookie
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(e -> e
                .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
                .accessDeniedHandler(deniedHandler))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/health", "/actuator/health").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/users").hasAuthority("USER_READ")
                .requestMatchers(HttpMethod.PUT, "/api/admin/users/*/role").hasAuthority("ASSIGN_ROLES")
                .requestMatchers(HttpMethod.GET, "/api/admin/alerts").hasAuthority("ALERT_MANAGE")
                .requestMatchers(HttpMethod.GET, "/api/admin/dashboard").hasAuthority("DASHBOARD_VIEW")
                .requestMatchers(HttpMethod.POST, "/api/host/events").hasAuthority("HOST_EVENT_INGEST")
                .requestMatchers(HttpMethod.GET, "/api/admin/audit").hasAuthority("AUDIT_READ")
                .requestMatchers(HttpMethod.POST, "/api/admin/users/*/restore").hasAuthority("ACCOUNT_RESTORE")
                .requestMatchers(HttpMethod.GET, "/api/resources").hasAuthority("RESOURCE_READ")
                .requestMatchers(HttpMethod.POST, "/api/resources").hasAuthority("RESOURCE_WRITE")
                .anyRequest().authenticated())
            .addFilterBefore(new SessionTokenFilter(loginService), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    // We authenticate with our own session tokens, so Spring's default generated user is not wanted.
    @Bean
    UserDetailsService noLocalUsers() {
        return new InMemoryUserDetailsManager();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of("http://localhost:5173"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}

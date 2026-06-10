package com.example.todo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Конфигурация безопасности для actuator endpoints.
 * Разделяет доступ: публичный health, метрики по роли METRICS,
 * остальные actuator-эндпоинты только для ADMIN.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /**
     * Цепочка безопасности для Actuator endpoints.
     * Приоритет выше (Order=1), чтобы обрабатывалась первой.
     */
    @Bean
    @Order(1)
    public SecurityFilterChain actuatorSecurityFilterChain(HttpSecurity http) throws Exception {
        http
            // Применяем только к /actuator/**
            .securityMatcher("/actuator/**")
            .authorizeHttpRequests(auth -> auth
                // Health endpoints - публичные (для Kubernetes probes)
                .requestMatchers("/actuator/health").permitAll()
                .requestMatchers("/actuator/health/**").permitAll()

                // Prometheus endpoint - требует роль METRICS
                // В production используйте network-level security или mTLS
                .requestMatchers("/actuator/prometheus").hasRole("METRICS")

                // Info endpoint - публичный (метаданные приложения)
                .requestMatchers("/actuator/info").permitAll()

                // Все остальные actuator endpoints - только для админов
                .requestMatchers("/actuator/**").hasRole("ADMIN")
            )
            // HTTP Basic Auth для Prometheus scraping
            .httpBasic(Customizer.withDefaults())
            // Отключаем CSRF для actuator (stateless endpoints)
            .csrf(csrf -> csrf.disable());

        return http.build();
    }

    /**
     * Цепочка безопасности для API endpoints.
     */
    @Bean
    @Order(2)
    public SecurityFilterChain apiSecurityFilterChain(HttpSecurity http) throws Exception {
        http
            .securityMatcher("/api/**", "/h2-console/**")
            .authorizeHttpRequests(auth -> auth
                // Демо-эндпоинты для генерации нагрузки - открыты (только для демо!)
                .requestMatchers("/api/demo/**").permitAll()
                // API доступен аутентифицированным пользователям
                .requestMatchers("/api/**").hasRole("USER")
                // H2 Console для разработки
                .requestMatchers("/h2-console/**").permitAll()
            )
            .httpBasic(Customizer.withDefaults())
            // Отключаем CSRF для REST API
            .csrf(csrf -> csrf.disable())
            // Для H2 Console
            .headers(headers -> headers.frameOptions(frame -> frame.disable()));

        return http.build();
    }

    /**
     * Пользователи для демонстрации.
     * В production используйте внешний identity provider!
     */
    @Bean
    public UserDetailsService userDetailsService(PasswordEncoder passwordEncoder) {
        // Обычный пользователь для API
        UserDetails user = User.builder()
                .username("user")
                .password(passwordEncoder.encode("user"))
                .roles("USER")
                .build();

        // Администратор с полным доступом
        UserDetails admin = User.builder()
                .username("admin")
                .password(passwordEncoder.encode("admin"))
                .roles("USER", "ADMIN", "METRICS")
                .build();

        // Технический пользователь для Prometheus
        // Имеет только доступ к метрикам
        UserDetails prometheus = User.builder()
                .username("prometheus")
                .password(passwordEncoder.encode("prometheus"))
                .roles("METRICS")
                .build();

        return new InMemoryUserDetailsManager(user, admin, prometheus);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}

package com.orderflow.security;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.micrometer.core.instrument.MeterRegistry;
import com.orderflow.api.StripeWebhookController;

import jakarta.servlet.DispatcherType;

@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(RateLimitProperties.class)
public class SecurityConfig {

    private static final RequestMatcher API = new AntPathRequestMatcher("/api/**");

    // Not a @Component: Boot would also register it as a plain servlet filter outside Spring Security
    @Bean
    public RateLimitFilter rateLimitFilter(RateLimitProperties properties, ObjectMapper objectMapper,
            MeterRegistry meterRegistry) {
        return new RateLimitFilter(properties, objectMapper, meterRegistry);
    }

    @Bean
    public FilterRegistrationBean<RateLimitFilter> rateLimitFilterRegistration(RateLimitFilter filter) {
        FilterRegistrationBean<RateLimitFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, LoginHandlers loginHandlers,
            RateLimitFilter rateLimitFilter) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                // JSP rendering and Boot's /error page are internal forwards, not new requests
                .dispatcherTypeMatchers(DispatcherType.FORWARD, DispatcherType.ERROR).permitAll()
                .requestMatchers("/users/login", "/users/register", "/api/v1/auth/register").permitAll()
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                // Liveness/readiness for the hosting platform; other actuator endpoints stay protected
                .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/products/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/payments/config").permitAll()
                // Authenticated by the Stripe-Signature HMAC, not a session
                .requestMatchers(HttpMethod.POST, StripeWebhookController.PATH).permitAll()
                // The React app's static files; it calls the API, which enforces access per endpoint
                .requestMatchers(HttpMethod.GET, "/", "/app", "/app/**").permitAll()
                .requestMatchers("/admin/**", "/api/v1/admin/**", "/actuator/**").hasRole("ADMIN")
                .requestMatchers("/customer/**", "/api/v1/cart/**", "/api/v1/checkout", "/api/v1/orders/**")
                    .hasRole("CUSTOMER")
                .anyRequest().authenticated())
            .formLogin(form -> form
                .loginPage("/users/login")
                .loginProcessingUrl("/users/login")
                .successHandler(loginHandlers)
                .failureHandler(loginHandlers)
                .permitAll())
            .logout(logout -> logout
                .logoutUrl("/users/logout")
                .logoutSuccessUrl("/users/login?logout")
                .deleteCookies("JSESSIONID"))
            // Cookie-based tokens work for JSP forms (hidden field) and for a JS client (X-XSRF-TOKEN header)
            .csrf(csrf -> csrf
                // Server-to-server call from Stripe: no browser session to forge, signature-checked instead
                .ignoringRequestMatchers(StripeWebhookController.PATH)
                .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
            .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class)
            // Before the login filter so password guessing is throttled; after CSRF so forged requests don't count
            .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
            .exceptionHandling(ex -> ex
                // API clients get status codes; browsers get the login page or their own dashboard
                .defaultAuthenticationEntryPointFor(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED), API)
                .defaultAuthenticationEntryPointFor(new LoginUrlAuthenticationEntryPoint("/users/login"),
                        request -> true)
                .accessDeniedHandler((request, response, denied) -> {
                    if (API.matches(request)) {
                        response.sendError(HttpStatus.FORBIDDEN.value());
                    } else {
                        response.sendRedirect("/");
                    }
                }));
        return http.build();
    }
}

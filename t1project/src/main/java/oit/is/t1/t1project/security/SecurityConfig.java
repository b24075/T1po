package oit.is.t1.t1project.security;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@EnableWebSecurity
public class SecurityConfig implements WebMvcConfigurer {

  private static final String H2_CONSOLE_ADMIN_ROLE = "H2_CONSOLE_ADMIN";
  private static final IpAddressMatcher LOCAL_IPV4 = new IpAddressMatcher("127.0.0.1");
  private static final IpAddressMatcher LOCAL_IPV6 = new IpAddressMatcher("::1");

  /**
   * H2 Consoleが有効なプロファイル（local・test・prod）でのみ、Consoleへのアクセスを共通管理者アカウントに限定する。
   * 管理者アカウントはプレイヤーのログインとは分け、HTTP Basic認証で確認する。
   * {@code t1.h2-console.local-only=true}（local）の場合は、同じ端末からのアクセスに限る。
   */
  @Bean
  @Order(1)
  @ConditionalOnProperty(name = "spring.h2.console.enabled", havingValue = "true")
  SecurityFilterChain h2ConsoleSecurityFilterChain(HttpSecurity http,
      @Value("${t1.h2-console.username}") String username,
      @Value("${t1.h2-console.password}") String password,
      @Value("${t1.h2-console.local-only}") boolean localOnly) throws Exception {
    InMemoryUserDetailsManager consoleAdmin = new InMemoryUserDetailsManager(
        User.withUsername(requireText(username, "T1_H2_CONSOLE_USERNAME"))
            .password(PasswordEncoderFactories.createDelegatingPasswordEncoder()
                .encode(requireText(password, "T1_H2_CONSOLE_PASSWORD")))
            .roles(H2_CONSOLE_ADMIN_ROLE)
            .build());

    AuthorizationManager<RequestAuthorizationContext> adminOnly =
        AuthorityAuthorizationManager.hasRole(H2_CONSOLE_ADMIN_ROLE);
    AuthorizationManager<RequestAuthorizationContext> sameHostOnly = (authentication, context) ->
        new AuthorizationDecision(isLocalRequest(context.getRequest()));
    AuthorizationManager<RequestAuthorizationContext> consoleAccess = localOnly
        ? AuthorizationManagers.allOf(sameHostOnly, adminOnly)
        : adminOnly;

    http
        .securityMatcher("/h2-console/**")
        .authenticationManager(new ProviderManager(new DaoAuthenticationProvider(consoleAdmin)))
        .authorizeHttpRequests(auth -> auth
            .anyRequest().access(consoleAccess))
        .httpBasic(Customizer.withDefaults())
        .csrf(csrf -> csrf.disable())
        .headers(headers -> headers
            .frameOptions(frameOptions -> frameOptions.sameOrigin()));
    return http.build();
  }

  private static boolean isLocalRequest(HttpServletRequest request) {
    return LOCAL_IPV4.matches(request) || LOCAL_IPV6.matches(request);
  }

  private static String requireText(String value, String environmentVariable) {
    if (value == null || value.isBlank()) {
      throw new IllegalStateException(environmentVariable + " を設定してください。");
    }
    return value;
  }

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http
        .authorizeHttpRequests(auth -> auth
            .requestMatchers("/login", "/error", "/manual.html").permitAll()
            .anyRequest().authenticated())
        .formLogin(login -> login
            .loginPage("/login")
            .defaultSuccessUrl("/mode", true)
            .failureUrl("/login?error=true")
            .permitAll())
        .logout(logout -> logout
            .logoutSuccessUrl("/login?logout=true")
            .permitAll());
    return http.build();
  }

  @Bean
  InMemoryUserDetailsManager userDetailsService() {
    return new InMemoryUserDetailsManager(
        User.withUsername("player1")
            .password("{noop}password")
            .roles("PLAYER")
            .build(),
        User.withUsername("player2")
            .password("{noop}password")
            .roles("PLAYER")
            .build());
  }

  @Override
  public void addViewControllers(ViewControllerRegistry registry) {
    registry.addViewController("/login").setViewName("login");
    registry.addViewController("/mode").setViewName("mode");
  }
}

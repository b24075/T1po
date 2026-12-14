package oit.is.t1.t1project.security;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@EnableWebSecurity
public class SecurityConfig implements WebMvcConfigurer {

  private static final IpAddressMatcher LOCAL_IPV4 = new IpAddressMatcher("127.0.0.1");
  private static final IpAddressMatcher LOCAL_IPV6 = new IpAddressMatcher("::1");

  /**
   * ローカル用プロファイルでのみ、H2 Consoleへのアクセスを同じ端末からに限って許可する。
   * アプリケーションのログインは要求せず、H2 ConsoleのDBログインを使う。
   */
  @Bean
  @Order(1)
  @Profile("local")
  SecurityFilterChain h2ConsoleSecurityFilterChain(HttpSecurity http) throws Exception {
    http
        .securityMatcher("/h2-console/**")
        .authorizeHttpRequests(auth -> auth
            .anyRequest().access((authentication, context) ->
                new AuthorizationDecision(isLocalRequest(context.getRequest()))))
        .csrf(csrf -> csrf.disable())
        .headers(headers -> headers
            .frameOptions(frameOptions -> frameOptions.sameOrigin()));
    return http.build();
  }

  private static boolean isLocalRequest(HttpServletRequest request) {
    return LOCAL_IPV4.matches(request) || LOCAL_IPV6.matches(request);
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

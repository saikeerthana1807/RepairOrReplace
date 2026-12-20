package home;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.*;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.*;
import org.springframework.security.web.*;

@SpringBootApplication
@EnableScheduling
public class App {

  public static void main(String[] args) {
    SpringApplication.run(App.class, args);
  }

  @Bean
  BCryptPasswordEncoder encoder() {
    return new BCryptPasswordEncoder();
  }

  @Bean
  UserDetailsService login(Accounts accounts) {
    return email -> {
      var u = accounts
        .findByEmail(email.strip().toLowerCase())
        .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
      return User.withUsername(u.email).password(u.hash).roles(u.role).disabled(!u.enabled).build();
    };
  }

  @Bean
  SecurityFilterChain security(
    HttpSecurity h,
    Accounts accounts,
    @Value("${REMEMBER_KEY:}") String key
  ) throws Exception {
    return h
      .authorizeHttpRequests(a ->
        a
          .requestMatchers("/api/public/**")
          .permitAll()
          .requestMatchers("/api/admin/**")
          .hasRole("ADMIN")
          .requestMatchers("/api/**")
          .authenticated()
          .anyRequest()
          .permitAll()
      )
      .exceptionHandling(e -> e.authenticationEntryPoint((q, r, x) -> r.setStatus(401)))
      .formLogin(f ->
        f
          .loginProcessingUrl("/api/login")
          .successHandler((q, r, x) -> r.setStatus(204))
          .failureHandler((q, r, x) -> r.setStatus(401))
      )
      .rememberMe(m ->
        m.key(key.isBlank() ? UUID.randomUUID().toString() : key).tokenValiditySeconds(1209600)
      )
      .logout(l -> l.logoutUrl("/api/logout").logoutSuccessHandler((q, r, x) -> r.setStatus(204)))
      .build();
  }
}

package pe.elmeson.inventario.config;

import java.io.IOException;
import java.util.*;
import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.*;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.LogoutFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.web.cors.*;
import jakarta.servlet.http.HttpServletResponse;
import pe.elmeson.inventario.security.*;

@Configuration
public class SecurityConfig {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean UserDetailsService userDetailsService(JdbcTemplate db) {
        return username -> {
            var rows=db.queryForList("SELECT usuario,password_hash,rol,activo FROM dbo.usuario WHERE usuario=?",username);
            if(rows.isEmpty()) throw new UsernameNotFoundException("Credenciales incorrectas");
            var u=rows.getFirst();
            return User.withUsername((String)u.get("usuario")).password((String)u.get("password_hash"))
                    .roles((String)u.get("rol")).disabled(!Boolean.TRUE.equals(u.get("activo"))).build();
        };
    }
    @Bean AuthenticationManager authenticationManager(UserDetailsService users,PasswordEncoder encoder) {
        var provider=new DaoAuthenticationProvider(users);provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }
    private static void json(HttpServletResponse response,int status,String detail) throws IOException {
        response.setStatus(status);response.setContentType("application/problem+json;charset=UTF-8");
        response.getWriter().write("{\"status\":"+status+",\"detail\":\""+detail+"\"}");
    }
    @Bean CorsConfigurationSource corsConfiguration(@Value("${app.cors.origins:http://localhost:4200}") String origins) {
        var config=new CorsConfiguration();
        config.setAllowedOrigins(Arrays.stream(origins.split(",")).map(String::strip).filter(s->!s.isEmpty()).toList());
        config.setAllowedMethods(List.of("GET","HEAD","POST","PUT","PATCH","DELETE","OPTIONS"));
        config.setAllowedHeaders(List.of("Content-Type","Authorization","X-CSRF-TOKEN","X-XSRF-TOKEN"));
        config.setAllowCredentials(true);
        var source=new UrlBasedCorsConfigurationSource();source.registerCorsConfiguration("/api/**",config);return source;
    }
    @Bean SecurityFilterChain securityFilterChain(HttpSecurity http,JdbcTemplate db,JwtService tokens,
            AuthenticationManager authentication,@Qualifier("corsConfiguration") CorsConfigurationSource cors,
            @Value("${app.jwt.secure-cookie:false}") boolean secure) throws Exception {
        var csrf=CookieCsrfTokenRepository.withHttpOnlyFalse();csrf.setHeaderName("X-CSRF-TOKEN");
        csrf.setCookieCustomizer(c->c.secure(secure).sameSite("Lax").path("/"));
        http.authenticationManager(authentication)
            .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .requestCache(c->c.disable()).cors(c->c.configurationSource(cors)).csrf(c->c.csrfTokenRepository(csrf))
            .authorizeHttpRequests(a->a
                .requestMatchers("/login.html","/css/**","/js/**","/assets/**","/*.js","/*.css","/favicon.ico","/index.html","/",
                    "/login","/dashboard","/productos","/movimientos","/transferencias","/control-stock","/reportes","/administracion",
                    "/api/csrf","/api/setup","/api/setup/status","/api/auth/login","/error").permitAll()
                .requestMatchers(HttpMethod.GET,"/actuator/health").permitAll()
                .requestMatchers(HttpMethod.GET,"/api/productos/**","/api/categorias","/api/unidades").authenticated()
                .requestMatchers("/api/productos/**","/api/categorias","/api/unidades").hasRole("ADMIN")
                .anyRequest().authenticated())
            .formLogin(f->f.loginPage("/login.html").loginProcessingUrl("/api/login").usernameParameter("usuario")
                .successHandler((q,r,a)->{tokens.issue(a.getName(),r);r.setStatus(204);})
                .failureHandler((q,r,e)->{
                    db.update("INSERT INTO dbo.auditoria(usuario_id,accion,entidad,resultado,descripcion) VALUES((SELECT id FROM dbo.usuario WHERE usuario=?),'ACCESO_FALLIDO','usuario','RECHAZADO','Credenciales inválidas')",q.getParameter("usuario"));
                    json(r,401,"Credenciales incorrectas o cuenta desactivada");
                }))
            .logout(l->l.logoutUrl("/api/logout").addLogoutHandler((q,r,a)->tokens.revoke(q,r))
                .logoutSuccessHandler((q,r,a)->r.setStatus(204)))
            .exceptionHandling(e->e.authenticationEntryPoint((q,r,x)->json(r,401,"Inicia sesión para continuar"))
                .accessDeniedHandler((q,r,x)->json(r,403,"No tienes permiso o la sesión debe actualizarse")))
            .addFilterBefore(new JwtAuthenticationFilter(tokens),LogoutFilter.class);
        return http.build();
    }
}

package pe.elmeson.inventario.security;

import java.io.IOException;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.filter.OncePerRequestFilter;

public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService tokens;
    public JwtAuthenticationFilter(JwtService tokens) {this.tokens=tokens;}
    @Override protected boolean shouldNotFilter(HttpServletRequest r) {
        return !r.getRequestURI().startsWith("/api/") || switch(r.getRequestURI()) {
            case "/api/login","/api/auth/login","/api/csrf","/api/setup","/api/setup/status" -> true;
            default -> false;
        };
    }
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
            throws ServletException,IOException {
        String token=JwtService.token(request);
        if (token!=null) {
            try { SecurityContextHolder.getContext().setAuthentication(tokens.authenticate(token)); }
            catch (JwtException | BadCredentialsException | IllegalArgumentException e) {
                SecurityContextHolder.clearContext();tokens.clearCookie(response);
                response.setStatus(401);response.setContentType("application/problem+json;charset=UTF-8");
                response.getWriter().write("{\"status\":401,\"detail\":\"La sesión venció o dejó de ser válida. Ingresa nuevamente.\"}");
                return;
            }
        }
        chain.doFilter(request,response);
    }
}

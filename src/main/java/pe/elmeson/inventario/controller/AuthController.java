package pe.elmeson.inventario.controller;

import java.util.Map;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.*;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.*;
import pe.elmeson.inventario.security.JwtService;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthenticationManager authentication;
    private final JwtService tokens;
    private final JdbcTemplate db;
    public AuthController(AuthenticationManager authentication,JwtService tokens,JdbcTemplate db) {
        this.authentication=authentication;this.tokens=tokens;this.db=db;
    }
    public record Login(@NotBlank @Size(max=50) String usuario,@NotBlank @Size(max=128) String password) {}
    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody Login input,HttpServletResponse response) {
        try {
            var auth=authentication.authenticate(new UsernamePasswordAuthenticationToken(input.usuario(),input.password()));
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(Map.of("expiresAt",tokens.issue(auth.getName(),response),"tokenType","JWT_COOKIE"));
        } catch (AuthenticationException e) {
            db.update("INSERT INTO dbo.auditoria(usuario_id,accion,entidad,resultado,descripcion) VALUES((SELECT id FROM dbo.usuario WHERE usuario=?),'ACCESO_FALLIDO','usuario','RECHAZADO','Credenciales inválidas')",input.usuario());
            return ResponseEntity.status(401).cacheControl(CacheControl.noStore())
                    .body(Map.of("status",401,"detail","Credenciales incorrectas o cuenta desactivada"));
        }
    }
}

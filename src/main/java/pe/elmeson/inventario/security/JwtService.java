package pe.elmeson.inventario.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.time.*;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseCookie;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    public static final String COOKIE = "meson_access";
    private static final String ISSUER = "el-meson-inventario";
    private final JdbcTemplate db;
    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final Duration ttl;
    private final boolean secure;

    public JwtService(JdbcTemplate db, Environment env,
            @Value("${app.jwt.secret:}") String secret,
            @Value("${app.jwt.ttl:PT15M}") Duration ttl,
            @Value("${app.jwt.secure-cookie:false}") boolean secure,
            @Value("${app.jwt.key-file:.local/jwt.key}") String keyFile) throws IOException {
        this.db=db;this.ttl=ttl;this.secure=secure;
        if (ttl.isNegative() || ttl.isZero() || ttl.compareTo(Duration.ofHours(8))>0)
            throw new IllegalArgumentException("La vigencia JWT debe estar entre 1 segundo y 8 horas");
        if (secret.isBlank()) {
            if (env.matchesProfiles("prod")) throw new IllegalStateException("Configura JWT_SECRET en producción");
            Path file=Path.of(keyFile);
            if (!Files.exists(file)) {
                Files.createDirectories(file.toAbsolutePath().getParent());
                byte[] bytes=new byte[48];new SecureRandom().nextBytes(bytes);
                try { Files.writeString(file,Base64.getEncoder().encodeToString(bytes),StandardOpenOption.CREATE_NEW); }
                catch (FileAlreadyExistsException ignored) { /* Otra instancia terminó de crear la clave. */ }
            }
            secret=Files.readString(file).strip();
        }
        byte[] bytes=secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length<32) throw new IllegalArgumentException("JWT_SECRET debe tener al menos 32 bytes");
        var key=new SecretKeySpec(bytes,"HmacSHA256");
        encoder=new NimbusJwtEncoder(new ImmutableSecret<>(key));
        var verifier=NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        verifier.setJwtValidator(JwtValidators.createDefaultWithIssuer(ISSUER));
        decoder=verifier;
    }

    public Instant issue(String username,HttpServletResponse response) {
        var user=user(username);Instant now=Instant.now();Instant expires=now.plus(ttl);
        var claims=JwtClaimsSet.builder().issuer(ISSUER).subject(username).issuedAt(now).notBefore(now)
                .expiresAt(expires).id(UUID.randomUUID().toString())
                .claim("uid",((Number)user.get("id")).longValue())
                .claim("credentials",fingerprint((String)user.get("password_hash"))).build();
        String token=encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),claims)).getTokenValue();
        cookie(response,token,ttl);
        db.update("INSERT INTO dbo.auditoria(usuario_id,accion,entidad,entidad_id,resultado,descripcion) VALUES(?,'INICIAR_SESION','usuario',?,'EXITOSO','Acceso mediante JWT')",user.get("id"),user.get("id"));
        return expires;
    }

    public Authentication authenticate(String token) {
        Jwt jwt=decoder.decode(token);
        if (jwt.getSubject()==null || jwt.getSubject().isBlank()
                || !(jwt.getClaims().get("uid") instanceof Number))
            throw new BadCredentialsException("Token incompleto");
        var user=user(jwt.getSubject());
        Instant expires=jwt.getExpiresAt();
        if (expires==null || !expires.isAfter(Instant.now()) || jwt.getId()==null
                || !Objects.equals(jwt.getClaimAsString("credentials"),fingerprint((String)user.get("password_hash")))
                || ((Number)user.get("id")).longValue()!=((Number)jwt.getClaims().get("uid")).longValue()
                || db.queryForObject("SELECT COUNT(*) FROM dbo.auditoria WHERE usuario_id=? AND accion='CERRAR_SESION' AND descripcion=?",Integer.class,user.get("id"),"JWT "+jwt.getId())>0)
            throw new BadCredentialsException("Token vencido o revocado");
        // El rol y las sedes se consultan vigentes; no se confía en permisos antiguos del token.
        return new UsernamePasswordAuthenticationToken(jwt.getSubject(),null,
                List.of(new SimpleGrantedAuthority("ROLE_"+user.get("rol"))));
    }

    public void revoke(HttpServletRequest request,HttpServletResponse response) {
        String token=token(request);
        if (token!=null) {
            try {
                Jwt jwt=decoder.decode(token);var user=user(jwt.getSubject());
                db.update("INSERT INTO dbo.auditoria(usuario_id,accion,entidad,entidad_id,resultado,descripcion) VALUES(?,'CERRAR_SESION','usuario',?,'EXITOSO',?)",user.get("id"),user.get("id"),"JWT "+jwt.getId());
            } catch (JwtException | BadCredentialsException ignored) { /* La cookie también se elimina si el token ya venció. */ }
        }
        cookie(response,"",Duration.ZERO);
    }

    public void clearCookie(HttpServletResponse response) { cookie(response,"",Duration.ZERO); }

    public static String token(HttpServletRequest request) {
        String header=request.getHeader("Authorization");
        if (header!=null && header.startsWith("Bearer ")) return header.substring(7);
        if (request.getCookies()!=null) for (Cookie cookie:request.getCookies())
            if (COOKIE.equals(cookie.getName())) return cookie.getValue();
        return null;
    }

    private Map<String,Object> user(String username) {
        var rows=db.queryForList("SELECT id,usuario,password_hash,rol,activo FROM dbo.usuario WHERE usuario=?",username);
        if (rows.isEmpty() || !Boolean.TRUE.equals(rows.getFirst().get("activo")))
            throw new BadCredentialsException("Cuenta inexistente o desactivada");
        return rows.getFirst();
    }
    private static String fingerprint(String value) {
        try { return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private void cookie(HttpServletResponse response,String value,Duration age) {
        response.addHeader("Set-Cookie",ResponseCookie.from(COOKIE,value).httpOnly(true).secure(secure)
                .sameSite("Lax").path("/").maxAge(age).build().toString());
        response.setHeader("Cache-Control","no-store");
    }
}

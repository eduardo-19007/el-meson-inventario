package pe.elmeson.inventario;

import java.net.*;
import java.net.http.*;
import java.util.regex.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties="spring.datasource.url=jdbc:h2:mem:mesonhttp;MODE=MSSQLServer;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
class SeguridadHttpTests {
    @Value("${local.server.port}") int port;
    @Autowired JdbcTemplate db;
    @Autowired PasswordEncoder encoder;
    HttpClient client;
    String csrf;
    @BeforeEach void preparar(){
        db.update("DELETE FROM dbo.usuario_sede");
        db.update("DELETE FROM dbo.auditoria");
        db.update("DELETE FROM dbo.usuario");
        db.update("INSERT INTO dbo.usuario(usuario,nombre,password_hash,rol,activo) VALUES('admin','Admin',?,'ADMIN',1)",encoder.encode("ClavePruebas123!"));
        db.update("INSERT INTO dbo.usuario(usuario,nombre,password_hash,rol,activo) VALUES('consulta','Consulta',?,'CONSULTOR',1)",encoder.encode("ClavePruebas123!"));
        client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();
    }
    HttpResponse<String> enviar(String path,String method,String body,boolean token)throws Exception{
        var r=HttpRequest.newBuilder(URI.create("http://localhost:"+port+path));
        if(token)r.header("X-CSRF-TOKEN",csrf);
        if(body!=null)r.header("Content-Type",path.equals("/api/login")?"application/x-www-form-urlencoded":"application/json");
        return client.send(r.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    void token()throws Exception{var r=enviar("/api/csrf","GET",null,false);assertEquals(200,r.statusCode());var m=Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"").matcher(r.body());assertTrue(m.find());csrf=m.group(1);}
    void login(String username)throws Exception{token();assertEquals(204,enviar("/api/login","POST","usuario="+username+"&password=ClavePruebas123%21",true).statusCode());token();}
    @Test void apiExigeSesion()throws Exception{assertEquals(401,enviar("/api/productos","GET",null,false).statusCode());}
    @Test void escrituraExigeCsrf()throws Exception{login("admin");assertEquals(403,enviar("/api/sedes","POST","{\"codigo\":\"X\",\"nombre\":\"Prueba\"}",false).statusCode());}
    @Test void consultorNoCreaSedesNiProductos()throws Exception{login("consulta");assertEquals(403,enviar("/api/sedes","POST","{\"codigo\":\"X\",\"nombre\":\"Prueba\"}",true).statusCode());assertEquals(403,enviar("/api/productos","POST","{}",true).statusCode());}
    @Test void administradorConsultaYCuentaDesactivadaPierdeSesion()throws Exception{login("admin");assertEquals(200,enviar("/api/me","GET",null,false).statusCode());db.update("UPDATE dbo.usuario SET activo=0 WHERE usuario='admin'");assertEquals(401,enviar("/api/me","GET",null,false).statusCode());}
    @Test void setupSeCierraDespuesDePrimeraCuenta()throws Exception{token();assertEquals(409,enviar("/api/setup","POST","{\"usuario\":\"nuevo\",\"nombre\":\"Nuevo\",\"password\":\"ClavePruebas123!\"}",true).statusCode());}
    @Test void administradorDescargaReporteExcel()throws Exception{
        login("admin");
        var respuesta=enviar("/api/reportes/existencias.xlsx","GET",null,false);
        assertEquals(200,respuesta.statusCode());
        assertTrue(respuesta.headers().firstValue("Content-Type").orElse("").contains("spreadsheetml"));
        assertTrue(respuesta.headers().firstValue("Content-Disposition").orElse("").contains("existencias_el_meson.xlsx"));
    }
    String jwt() throws Exception {
        token();
        var r=enviar("/api/auth/login","POST","{\"usuario\":\"admin\",\"password\":\"ClavePruebas123!\"}",true);
        assertEquals(200,r.statusCode(),r.body());
        String cookie=r.headers().allValues("Set-Cookie").stream().filter(v->v.startsWith("meson_access=")).findFirst().orElseThrow();
        assertTrue(cookie.toLowerCase().contains("httponly"));
        assertTrue(cookie.toLowerCase().contains("samesite=lax"));
        assertFalse(r.headers().allValues("Set-Cookie").stream().anyMatch(v->v.startsWith("JSESSIONID=")));
        return cookie.substring("meson_access=".length(),cookie.indexOf(';'));
    }
    HttpResponse<String> bearer(String token) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://localhost:"+port+"/api/me"))
            .header("Authorization","Bearer "+token).GET().build(),HttpResponse.BodyHandlers.ofString());
    }
    @Test void loginJsonEmiteJwtFirmadoSinSesionHttp() throws Exception {
        String token=jwt();
        assertEquals(3,token.split("\\.").length);
        assertEquals(200,bearer(token).statusCode());
    }
    @Test void cerrarSesionInvalidaTambienLaCopiaDelJwt() throws Exception {
        String access=jwt();token();
        assertEquals(204,enviar("/api/logout","POST",null,true).statusCode());
        assertEquals(401,bearer(access).statusCode());
    }
    @Test void jwtAlteradoNoPermiteConsultarPerfil() throws Exception {
        String access=jwt();String[] parts=access.split("\\.");
        char first=parts[2].charAt(0);parts[2]=(first=='A'?'B':'A')+parts[2].substring(1);
        assertEquals(401,bearer(String.join(".",parts)).statusCode());
    }
    @Test void cambiarPasswordInvalidaJwtAnterior() throws Exception {
        String access=jwt();db.update("UPDATE dbo.usuario SET password_hash=? WHERE usuario='admin'",encoder.encode("OtraClaveSegura123!"));
        assertEquals(401,bearer(access).statusCode());
    }
    @Test void cambioDeRolSeAplicaSinEsperarVencimientoDelJwt() throws Exception {
        jwt();token();
        db.update("UPDATE dbo.usuario SET rol='CONSULTOR' WHERE usuario='admin'");
        assertEquals(200,enviar("/api/me","GET",null,false).statusCode());
        assertEquals(403,enviar("/api/sedes","POST","{\"codigo\":\"RESTRINGIDA\",\"nombre\":\"Prueba\"}",true).statusCode());
    }
    @Test void rutasAngularYSaludSePuedenAbrirSinSesion() throws Exception {
        assertEquals(200,enviar("/dashboard","GET",null,false).statusCode());
        var health=enviar("/actuator/health","GET",null,false);
        assertEquals(200,health.statusCode());assertTrue(health.body().contains("UP"));
    }
    @Test void busquedaFiltraNombreCategoriaYEstadoEnServidor() throws Exception {
        jwt();
        db.update("INSERT INTO dbo.categoria(nombre,activo) VALUES('Filtro Carnes',1)");
        db.update("INSERT INTO dbo.unidad(codigo,nombre) VALUES('FILT','Unidad filtro')");
        int cat=db.queryForObject("SELECT id FROM dbo.categoria WHERE nombre='Filtro Carnes'",Integer.class);
        int unit=db.queryForObject("SELECT id FROM dbo.unidad WHERE codigo='FILT'",Integer.class);
        db.update("INSERT INTO dbo.producto(codigo,nombre,categoria_id,unidad_id,activo) VALUES('FIL-A','Pollo fresco',?,?,1)",cat,unit);
        db.update("INSERT INTO dbo.producto(codigo,nombre,categoria_id,unidad_id,activo) VALUES('FIL-B','Arroz',?,?,1)",cat,unit);
        db.update("INSERT INTO dbo.producto(codigo,nombre,categoria_id,unidad_id,activo) VALUES('FIL-C','Pollo retirado',?,?,0)",cat,unit);
        var r=enviar("/api/productos?q=pollo&categoriaId="+cat+"&activo=true","GET",null,false);
        assertEquals(200,r.statusCode());assertTrue(r.body().contains("Pollo fresco"));
        assertFalse(r.body().contains("Arroz"));assertFalse(r.body().contains("Pollo retirado"));
    }
}

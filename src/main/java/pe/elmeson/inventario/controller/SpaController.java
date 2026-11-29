package pe.elmeson.inventario.controller;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
@Controller
public class SpaController {
    @GetMapping({"/login","/dashboard","/productos","/movimientos","/transferencias","/control-stock","/reportes","/administracion"})
    public String angular() { return "forward:/index.html"; }
}

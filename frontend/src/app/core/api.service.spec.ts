import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ApiService } from './api.service';

describe('Contrato de API', () => {
  beforeEach(() => TestBed.configureTestingModule({ providers: [provideHttpClient(),provideHttpClientTesting()] }));
  afterEach(() => TestBed.inject(HttpTestingController).verify());
  it('autentica por JSON con CSRF y renueva el token CSRF después del acceso', () => {
    const api=TestBed.inject(ApiService), mock=TestBed.inject(HttpTestingController);
    api.login('admin','clave-de-prueba').subscribe();
    mock.expectOne('/api/csrf').flush({token:'csrf-inicial',headerName:'X-CSRF-TOKEN'});
    const login=mock.expectOne('/api/auth/login');
    expect(login.request.body).toEqual({usuario:'admin',password:'clave-de-prueba'});
    expect(login.request.headers.get('X-CSRF-TOKEN')).toBe('csrf-inicial');
    login.flush({tokenType:'JWT_COOKIE',expiresAt:'2030-01-01T00:00:00Z'});
    api.csrfToken().subscribe();
    mock.expectOne('/api/csrf').flush({token:'renovado',headerName:'X-CSRF-TOKEN'});
  });
  it('envía filtros al servidor sin convertir false en un filtro vacío', () => {
    TestBed.inject(ApiService).productos({q:' Pollo ',categoriaId:2,activo:false}).subscribe();
    const req=TestBed.inject(HttpTestingController).expectOne(r=>r.url==='/api/productos');
    expect(req.request.params.get('q')).toBe('Pollo');
    expect(req.request.params.get('categoriaId')).toBe('2');expect(req.request.params.get('activo')).toBe('false');req.flush([]);
  });
});

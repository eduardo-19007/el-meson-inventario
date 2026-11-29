import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter, Router } from '@angular/router';
import { vi } from 'vitest';
import { authInterceptor } from './auth.interceptor';
import { SessionState } from './session-state.service';

describe('Autorización HTTP', () => {
  beforeEach(() => TestBed.configureTestingModule({ providers: [
    provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting(), provideRouter([])
  ] }));
  afterEach(() => TestBed.inject(HttpTestingController).verify());
  it('envía las cookies JWT únicamente a la API propia', () => {
    const http=TestBed.inject(HttpClient), mock=TestBed.inject(HttpTestingController);
    http.get('/api/me').subscribe();
    const req=mock.expectOne('/api/me');expect(req.request.withCredentials).toBe(true);req.flush({});
    http.get('https://example.org/public').subscribe();
    const external=mock.expectOne('https://example.org/public');expect(external.request.withCredentials).toBe(false);external.flush({});
  });
  it('limpia el perfil y redirige cuando vence el JWT', () => {
    const state=TestBed.inject(SessionState), router=TestBed.inject(Router);
    state.perfil.set({ id:1,usuario:'admin',nombre:'Admin',rol:'ADMIN',activo:true,sedes:[] });
    const navigate=vi.spyOn(router,'navigate').mockResolvedValue(true);
    TestBed.inject(HttpClient).get('/api/me').subscribe({error:()=>undefined});
    TestBed.inject(HttpTestingController).expectOne('/api/me').flush({}, {status:401,statusText:'Unauthorized'});
    expect(state.perfil()).toBeNull();expect(state.expirada()).toBe(true);expect(navigate).toHaveBeenCalledWith(['/login']);
  });
  it('un permiso denegado no cierra la sesión', () => {
    const router=TestBed.inject(Router), navigate=vi.spyOn(router,'navigate').mockResolvedValue(true);
    TestBed.inject(HttpClient).get('/api/usuarios').subscribe({error:()=>undefined});
    TestBed.inject(HttpTestingController).expectOne('/api/usuarios').flush({}, {status:403,statusText:'Forbidden'});
    expect(navigate).not.toHaveBeenCalled();
  });
});

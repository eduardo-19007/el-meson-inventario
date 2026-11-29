import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, catchError, finalize, map, of, switchMap, tap } from 'rxjs';
import { ApiService } from './api.service';
import { Perfil } from './models';
import { SessionState } from './session-state.service';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  private readonly state = inject(SessionState);
  readonly perfil = this.state.perfil;
  readonly esAdmin = computed(() => this.perfil()?.rol === 'ADMIN');

  cargarPerfil(): Observable<boolean> {
    if (this.perfil()) return of(true);
    return this.api.me().pipe(
      tap((perfil) => this.perfil.set(perfil)),
      map(() => true),
      catchError(() => { this.state.clear(); return of(false); })
    );
  }

  login(usuario: string, password: string): Observable<Perfil> {
    return this.api.login(usuario, password).pipe(
      switchMap(() => this.api.me()),
      tap((perfil) => { this.perfil.set(perfil); this.state.expirada.set(false); })
    );
  }

  logout(): void {
    this.api.logout().pipe(finalize(() => {
      this.state.clear();
      void this.router.navigate(['/login']);
    })).subscribe({ error: () => undefined });
  }
}

import { Injectable, signal } from '@angular/core';
import { Perfil } from './models';

@Injectable({ providedIn: 'root' })
export class SessionState {
  readonly perfil = signal<Perfil | null>(null);
  readonly expirada = signal(false);
  clear(expirada = false): void { this.perfil.set(null); this.expirada.set(expirada); }
}

import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { SessionState } from './session-state.service';

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const router = inject(Router);
  const state = inject(SessionState);
  // El navegador envía el JWT HttpOnly. No se copia a localStorage ni a código JavaScript.
  const api = request.url.startsWith('/api/');
  return next(api ? request.clone({ withCredentials: true }) : request).pipe(catchError((error: HttpErrorResponse) => {
    if (api && error.status === 401 && !request.url.endsWith('/login')) {
      state.clear(true);
      void router.navigate(['/login']);
    }
    return throwError(() => error);
  }));
};

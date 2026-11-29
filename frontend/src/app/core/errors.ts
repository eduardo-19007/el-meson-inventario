import { HttpErrorResponse } from '@angular/common/http';
import { ApiProblem } from './models';

export function apiError(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    const problem = error.error && typeof error.error === 'object' ? error.error as ApiProblem : null;
    if (problem?.detail) {
      return [problem.detail, ...Object.values(problem.errores || {})].join(' ');
    }
    if (error.status === 0 || [502, 503, 504].includes(error.status)) {
      return 'No se pudo conectar con el servidor. Comprueba que el backend esté iniciado en el puerto 8080.';
    }
    if (error.status === 500) {
      return 'El servidor no pudo procesar la solicitud. Revisa la terminal del backend; si está apagado, inícialo en el puerto 8080.';
    }
    if (error.status === 401) return 'La sesión venció o las credenciales son incorrectas. Ingresa nuevamente.';
    if (error.status === 403) return 'No tienes permiso para esta operación o debes iniciar sesión nuevamente.';
    return 'No se pudo completar la operación.';
  }
  return 'Ocurrió un error inesperado.';
}
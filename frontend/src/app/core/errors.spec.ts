import { HttpErrorResponse } from '@angular/common/http';
import { describe, expect, it } from 'vitest';
import { apiError } from './errors';

describe('Mensajes de errores de API', () => {
  it('explica una conexión rechazada sin confundirla con una contraseña incorrecta', () => {
    expect(apiError(new HttpErrorResponse({ status: 0 }))).toContain('puerto 8080');
    expect(apiError(new HttpErrorResponse({ status: 502, error: '<html>Error</html>' }))).toContain('backend');
  });
  it('muestra una explicación cuando el proxy devuelve un error sin JSON', () => {
    expect(apiError(new HttpErrorResponse({ status: 500, error: '' }))).toContain('terminal del backend');
  });
  it('conserva los detalles y validaciones enviados por el servidor', () => {
    expect(apiError(new HttpErrorResponse({ status: 400, error: { detail: 'Datos inválidos', errores: { cantidad: 'Debe ser positiva' } } })))
      .toBe('Datos inválidos Debe ser positiva');
  });
});
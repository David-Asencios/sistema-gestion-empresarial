import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject, Injectable, signal } from '@angular/core';
import { catchError, throwError } from 'rxjs';

export interface Perfil {
  id: number;
  username: string;
  nombreCompleto: string;
  rol: 'ADMINISTRADOR' | 'COMERCIAL';
  activo: boolean;
  requiereCambioClave: boolean;
}

@Injectable({ providedIn: 'root' })
export class SesionLocal {
  readonly perfil = signal<Perfil | null>(null);
  readonly aviso = signal('');
}

export const sesionInterceptor: HttpInterceptorFn = (req, next) => {
  const sesion = inject(SesionLocal);
  return next(req).pipe(catchError((err: unknown) => {
    if (err instanceof HttpErrorResponse && err.status === 401 && sesion.perfil() &&
        req.url.startsWith('/api/') && req.url !== '/api/auth/login') {
      sesion.perfil.set(null);
      sesion.aviso.set('Tu sesión terminó. Ingresa nuevamente.');
    }
    return throwError(() => err);
  }));
};

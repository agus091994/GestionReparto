import { HttpErrorResponse } from '@angular/common/http';

export function mensajeError(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0 || error.status === 504) {
      return 'No hay conexión con el servidor. Tus datos siguen acá: probá de nuevo.';
    }
    const cuerpo = error.error as { detail?: string; campos?: Record<string, string> } | null;
    const campos = Object.entries(cuerpo?.campos ?? {}).map(([campo, m]) => `${campo}: ${m}`);
    if (campos.length) return campos.join('. ');
    if (cuerpo?.detail) return cuerpo.detail;
  }
  return 'Ocurrió un error inesperado. Probá de nuevo.';
}

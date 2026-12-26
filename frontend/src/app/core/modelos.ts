export type Rol = 'ADMIN' | 'VENDEDOR';

export interface Usuario {
  id: number;
  nombre: string;
  email: string;
  rol: Rol;
  activo: boolean;
}

export interface DatosUsuario {
  nombre: string;
  email: string;
  password: string | null;
  rol: Rol;
}

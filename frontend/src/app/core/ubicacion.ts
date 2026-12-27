export interface Coordenadas {
  latitud: number | null;
  longitud: number | null;
}

/** Nunca falla: sin permiso, señal o HTTPS devuelve nulos y la operación sigue igual. */
export function ubicacionActual(): Promise<Coordenadas> {
  const vacia = { latitud: null, longitud: null };
  if (!navigator.geolocation) return Promise.resolve(vacia);
  return new Promise((listo) =>
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => listo({ latitud: +coords.latitude.toFixed(6), longitud: +coords.longitude.toFixed(6) }),
      () => listo(vacia),
      { enableHighAccuracy: true, timeout: 10000, maximumAge: 60000 },
    ),
  );
}

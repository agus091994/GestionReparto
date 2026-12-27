package com.gestionreparto.ruta;

import java.util.ArrayList;
import java.util.List;

/**
 * Ordena puntos para recorrerlos en poco camino: va siempre al más cercano y después deshace los cruces.
 * Mide en línea recta, no por calles.
 */
final class Cercania {

    record Punto(double latitud, double longitud) {
    }

    private Cercania() {
    }

    /** Devuelve las posiciones de los puntos en el orden de visita. Sin origen, elige el mejor comienzo. */
    static List<Integer> ordenar(Punto origen, List<Punto> puntos) {
        if (puntos.isEmpty()) {
            return List.of();
        }
        var todos = new ArrayList<>(puntos);
        if (origen != null) {
            todos.add(origen);
        }
        var d = distancias(todos);
        int[] mejor = null;
        int desde = origen != null ? puntos.size() : 0;
        int hasta = origen != null ? desde : puntos.size() - 1;
        for (int inicio = desde; inicio <= hasta; inicio++) {
            var camino = alMasCercano(d, inicio);
            descruzar(camino, d, origen != null);
            if (mejor == null || largo(camino, d) < largo(mejor, d)) {
                mejor = camino;
            }
        }
        var orden = new ArrayList<Integer>();
        for (int i : mejor) {
            if (i < puntos.size()) {
                orden.add(i);
            }
        }
        return orden;
    }

    private static int[] alMasCercano(double[][] d, int inicio) {
        var visto = new boolean[d.length];
        var camino = new int[d.length];
        camino[0] = inicio;
        visto[inicio] = true;
        for (int paso = 1; paso < d.length; paso++) {
            int cercano = -1;
            for (int i = 0; i < d.length; i++) {
                if (!visto[i] && (cercano < 0 || d[camino[paso - 1]][i] < d[camino[paso - 1]][cercano])) {
                    cercano = i;
                }
            }
            camino[paso] = cercano;
            visto[cercano] = true;
        }
        return camino;
    }

    /** Da vuelta tramos mientras eso acorte el camino (2-opt). */
    private static void descruzar(int[] c, double[][] d, boolean inicioFijo) {
        boolean mejoro = true;
        while (mejoro) {
            mejoro = false;
            for (int i = inicioFijo ? 1 : 0; i < c.length - 1; i++) {
                for (int j = i + 1; j < c.length; j++) {
                    double antes = (i > 0 ? d[c[i - 1]][c[i]] : 0) + (j < c.length - 1 ? d[c[j]][c[j + 1]] : 0);
                    double despues = (i > 0 ? d[c[i - 1]][c[j]] : 0) + (j < c.length - 1 ? d[c[i]][c[j + 1]] : 0);
                    if (despues < antes - 1e-6) {
                        for (int a = i, b = j; a < b; a++, b--) {
                            int t = c[a];
                            c[a] = c[b];
                            c[b] = t;
                        }
                        mejoro = true;
                    }
                }
            }
        }
    }

    private static double largo(int[] camino, double[][] d) {
        double total = 0;
        for (int i = 1; i < camino.length; i++) {
            total += d[camino[i - 1]][camino[i]];
        }
        return total;
    }

    private static double[][] distancias(List<Punto> puntos) {
        int n = puntos.size();
        var d = new double[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < i; j++) {
                d[i][j] = d[j][i] = metros(puntos.get(i), puntos.get(j));
            }
        }
        return d;
    }

    static double metros(Punto a, Punto b) {
        double lat = Math.toRadians(b.latitud() - a.latitud());
        double lng = Math.toRadians(b.longitud() - a.longitud());
        double h = Math.pow(Math.sin(lat / 2), 2) + Math.cos(Math.toRadians(a.latitud()))
                * Math.cos(Math.toRadians(b.latitud())) * Math.pow(Math.sin(lng / 2), 2);
        return 2 * 6_371_000 * Math.asin(Math.min(1, Math.sqrt(h)));
    }
}

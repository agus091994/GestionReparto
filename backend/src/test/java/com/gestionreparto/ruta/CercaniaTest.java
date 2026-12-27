package com.gestionreparto.ruta;

import com.gestionreparto.ruta.Cercania.Punto;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CercaniaTest {

    /** Sobre una misma calle, en desorden: 2, 0, 3, 1. */
    private static final List<Punto> CALLE = List.of(punto(2), punto(0), punto(3), punto(1));

    @Test
    void recorreLaCalleDeUnaPuntaALaOtra() {
        assertThat(Cercania.ordenar(punto(-1), CALLE)).containsExactly(1, 3, 0, 2);
        assertThat(Cercania.ordenar(punto(9), CALLE)).containsExactly(2, 0, 3, 1);
        assertThat(Cercania.ordenar(null, CALLE)).isIn(List.of(1, 3, 0, 2), List.of(2, 0, 3, 1));
    }

    @Test
    void casosMinimos() {
        assertThat(Cercania.ordenar(punto(0), List.of())).isEmpty();
        assertThat(Cercania.ordenar(null, List.of(punto(5)))).containsExactly(0);
        assertThat(Cercania.ordenar(punto(0), List.of(punto(1), punto(1)))).containsExactlyInAnyOrder(0, 1);
    }

    /** Contra probar todos los órdenes posibles, en 200 repartos al azar por la ciudad. */
    @Test
    void quedaCercaDelMejorRecorridoPosible() {
        var azar = new Random(7);
        double suma = 0;
        for (int caso = 0; caso < 200; caso++) {
            var origen = new Punto(-34.6 + azar.nextDouble() / 10, -58.5 + azar.nextDouble() / 10);
            var puntos = IntStream.range(0, 7)
                    .mapToObj(i -> new Punto(-34.6 + azar.nextDouble() / 10, -58.5 + azar.nextDouble() / 10)).toList();
            var orden = Cercania.ordenar(origen, puntos);
            assertThat(orden).containsExactlyInAnyOrder(0, 1, 2, 3, 4, 5, 6);
            suma += largo(origen, puntos, orden) / mejor(origen, puntos, new ArrayList<>());
        }
        assertThat(suma / 200).isLessThan(1.05);
    }

    @Test
    void cienParadasNoTardan() {
        var azar = new Random(1);
        var puntos = IntStream.range(0, 100).mapToObj(i -> new Punto(-34 + azar.nextDouble(), -58 + azar.nextDouble())).toList();
        long inicio = System.nanoTime();
        assertThat(Cercania.ordenar(null, puntos)).hasSize(100).doesNotHaveDuplicates();
        assertThat(System.nanoTime() - inicio).isLessThan(3_000_000_000L);
    }

    private static double mejor(Punto origen, List<Punto> puntos, List<Integer> camino) {
        if (camino.size() == puntos.size()) {
            return largo(origen, puntos, camino);
        }
        double mejor = Double.MAX_VALUE;
        for (int i = 0; i < puntos.size(); i++) {
            if (!camino.contains(i)) {
                camino.add(i);
                mejor = Math.min(mejor, mejor(origen, puntos, camino));
                camino.removeLast();
            }
        }
        return mejor;
    }

    private static double largo(Punto origen, List<Punto> puntos, List<Integer> orden) {
        double total = 0;
        var actual = origen;
        for (int i : orden) {
            total += Cercania.metros(actual, puntos.get(i));
            actual = puntos.get(i);
        }
        return total;
    }

    private static Punto punto(int cuadra) {
        return new Punto(-34.6, -58.4 + cuadra * 0.001);
    }
}

package com.gestionreparto.cliente;

import com.gestionreparto.comun.errores.NegocioException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TelefonoTest {

    @ParameterizedTest
    @CsvSource({"5491155551234,5491155551234", "+54 9 11 5555-1234,5491155551234", "549 (2291) 45-1234,5492291451234",
            "+598 99 123 456,59899123456"})
    void acepta(String ingresado, String esperado) {
        assertThat(Telefono.normalizar(ingresado)).isEqualTo(esperado);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1155551234", "01155551234", "541155551234", "54901155551234", "549111555551234",
            "5490115555123", "54911555512", "abc", "+0123456789"})
    void rechaza(String ingresado) {
        assertThatThrownBy(() -> Telefono.normalizar(ingresado)).isInstanceOf(NegocioException.class);
    }
}

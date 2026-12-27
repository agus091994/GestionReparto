package com.gestionreparto.alerta;

public enum Causa {
    CARGA_MAL_REGISTRADA("carga mal registrada"),
    VENTA_MAL_CARGADA("venta mal cargada"),
    DEVOLUCION_SIN_REGISTRAR("devolución sin registrar"),
    OTRA("otra causa");

    final String texto;

    Causa(String texto) {
        this.texto = texto;
    }
}

package com.example.endpoint.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import org.junit.jupiter.api.Test;

class ConversationStateStoreTest {

    @Test
    void estadoPorDefectoEsNinguno() {
        assertInstanceOf(Pendiente.Ninguno.class, new ConversationStateStore().get("c-1"));
    }

    @Test
    void setYGetConservanElEstado() {
        ConversationStateStore store = new ConversationStateStore();
        Pendiente pendiente = new Pendiente.EsperandoPedidoRastreo();

        store.set("c-1", pendiente);

        assertEquals(pendiente, store.get("c-1"));
    }

    @Test
    void limpiarVuelveANinguno() {
        ConversationStateStore store = new ConversationStateStore();
        store.set("c-1", new Pendiente.EsperandoPedidoRastreo());

        store.limpiar("c-1");

        assertInstanceOf(Pendiente.Ninguno.class, store.get("c-1"));
    }
}

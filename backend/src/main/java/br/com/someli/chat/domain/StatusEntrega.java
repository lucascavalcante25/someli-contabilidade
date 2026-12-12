package br.com.someli.chat.domain;

/** ✓ cinza (gravada), ✓✓ cinza (chegou a todos) e ✓✓ azul (todos leram). */
public enum StatusEntrega {
    ENVIADA,
    ENTREGUE,
    LIDA;

    /** Status agregado a partir dos recibos dos destinatários. */
    public static StatusEntrega de(long destinatarios, long entregues, long lidas) {
        if (destinatarios <= 0) {
            return ENVIADA;
        }
        if (lidas >= destinatarios) {
            return LIDA;
        }
        if (entregues >= destinatarios) {
            return ENTREGUE;
        }
        return ENVIADA;
    }
}

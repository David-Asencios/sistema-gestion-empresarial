package com.gestioncomercial.backend.auth;

import org.springframework.stereotype.Component;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Component
class IntentosLogin {
    private record Ventana(int cuenta, long vence) {}
    private final Map<String, Ventana> ips = new HashMap<>();
    private final Map<String, Ventana> fallos = new HashMap<>();

    synchronized int admitir(String ip, String usuario) {
        long ahora = Instant.now().getEpochSecond();
        ips.values().removeIf(v -> v.vence() <= ahora);
        fallos.values().removeIf(v -> v.vence() <= ahora);
        Ventana origen = ips.getOrDefault(ip, new Ventana(0, ahora + 60));
        if (origen.cuenta() >= 30) return (int) (origen.vence() - ahora);
        if (ips.size() >= 4096 && !ips.containsKey(ip)) return 60;
        ips.put(ip, new Ventana(origen.cuenta() + 1, origen.vence()));
        Ventana cuenta = fallos.get(usuario);
        return cuenta != null && cuenta.cuenta() >= 5 ? (int) (cuenta.vence() - ahora) : 0;
    }

    synchronized void fallo(String usuario) {
        long ahora = Instant.now().getEpochSecond();
        if (fallos.size() >= 4096 && !fallos.containsKey(usuario)) return;
        Ventana cuenta = fallos.getOrDefault(usuario, new Ventana(0, ahora + 900));
        int cantidad = cuenta.cuenta() + 1;
        fallos.put(usuario, new Ventana(cantidad, cantidad == 5 ? ahora + 900 : cuenta.vence()));
    }

    synchronized void exito(String usuario) {
        fallos.remove(usuario);
    }
}

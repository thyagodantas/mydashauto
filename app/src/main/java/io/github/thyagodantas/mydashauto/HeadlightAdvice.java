package io.github.thyagodantas.mydashauto;

import java.util.Objects;

/** Decides when to suggest the headlights. The car screen going dark is how we know they are already on. */
public class HeadlightAdvice {
    private String reason;
    private long since;
    private String candidate;
    private long candidateAt;

    /** The line to show, or null. A new reason must hold for 3 s and shows for 20 s, again after 15 minutes. */
    public String update(Telemetry.State s, Outside.Weather weather, boolean highway, long now) {
        String found = find(s, weather, highway);
        if (!Objects.equals(found, candidate)) {
            candidate = found;
            candidateAt = now;
        }
        if (found == null || now - candidateAt < 3_000) return null;
        if (!found.equals(reason) || now - since > 15 * 60_000) {
            reason = found;
            since = now;
        }
        return now - since < 20_000 ? found : null;
    }

    private static String find(Telemetry.State s, Outside.Weather weather, boolean highway) {
        float speed = s.speedKmh() == null ? 0f : s.speedKmh();
        if (s.night() || speed < 5f) return null;
        if (weather != null) {
            if (weather.wet()) return "Chuva na região: ligue o farol";
            if (weather.sky() == Outside.Sky.FOG || weather.visibilityM() < 1_500) return "Neblina na região: ligue o farol";
            if (!weather.daylight()) return "Já escureceu: ligue o farol";
        }
        return highway && speed > 45f ? "Rodovia: ligue o farol baixo" : null;
    }
}

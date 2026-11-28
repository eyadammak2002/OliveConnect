package oliveconnectBE.config;

import java.time.ZoneId;

/** Fuseau de la coopérative : sert à découper les réceptions par journée (clé de partition). */
public final class ResourceTime {

    public static final ZoneId ZONE = ZoneId.of("Africa/Tunis");

    private ResourceTime() { }
}

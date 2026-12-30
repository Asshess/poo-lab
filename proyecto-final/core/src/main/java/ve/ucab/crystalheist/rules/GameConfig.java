package ve.ucab.crystalheist.rules;

/**
 * Constantes de balance del juego. Un único lugar para ajustar jugando
 * (regla de oro 5: cero números mágicos fuera de aquí).
 *
 * <p>Los valores son los del enunciado, sección 4 de
 * {@code docs/plan/01-requisitos-y-reglas.md}. Las fórmulas puras
 * (velocidad con peso, radio de brillo, radio de detección) se exponen como
 * métodos estáticos para poder probarlas sin instanciar nada.</p>
 */
public final class GameConfig {

    private GameConfig() {
    }

    // Mundo y tiempo
    public static final int TILE_SIZE = 32;
    public static final int TICK_RATE = 30;
    public static final int SNAPSHOT_RATE = 20;
    public static final int MATCH_SECONDS = 8 * 60;
    public static final int FINAL_COUNTDOWN_SECONDS = 10;
    public static final int CRYSTALS_TO_WIN = 10;
    /** Segundos entre robos de un rival en la bóveda (RF-22, ambig. 1 de 01 §3). */
    public static final float STEAL_SECONDS = 2f;
    /** Duración de la muerte súbita cuando el límite global termina en empate (ambig. 3). */
    public static final int SUDDEN_DEATH_SECONDS = 30;

    // Cristales, masa y brillo
    public static final float WEIGHT_COEFFICIENT = 0.15f;
    public static final float GLOW_BASE = 1.5f;
    public static final float GLOW_PER_CRYSTAL = 0.35f;
    public static final float DETECT_BASE = 4.0f;
    public static final float DETECT_PER_CRYSTAL = 0.5f;
    public static final float CRYSTAL_SPAWN_SECONDS = 6f;
    public static final int MAX_LOOSE_CRYSTALS = 8;
    /**
     * Dispersión (en casillas) de los cristales al nacer del Núcleo: la
     * posición es el centro de la casilla ± la mitad de este valor, para que
     * los cristales apilados se distingan (determinista con la semilla
     * inyectada).
     */
    public static final float CRYSTAL_SPAWN_SCATTER = 0.7f;

    // Respawn y bonus
    public static final float RESPAWN_SECONDS = 5f;
    public static final float SPAWN_INVULNERABLE_SECONDS = 2f;
    public static final float BONUS_DROP_CHANCE = 0.25f;
    /** Tamaño (en casillas) del hitbox de un bonus en el mapa. */
    public static final float BONUS_SIZE = 0.5f;
    /** HP que cura la Poción de Salud (RF-19, 01 §4.4). */
    public static final int HEAL_AMOUNT = 30;
    /** Coeficiente de peso con Propulsor activo (01 §4.3: 0,15 → 0,075). */
    public static final float BOOSTER_WEIGHT_COEFFICIENT = 0.075f;
    /** Multiplicador de velocidad con Propulsor activo (+25 %, 01 §4.3). */
    public static final float BOOSTER_SPEED_MULT = 1.25f;
    /** Duración del Propulsor en segundos (01 §4.4). */
    public static final float BOOSTER_DURATION_SECONDS = 6f;
    /** Duración de la ventana «cooldown a cero» del Supercargador (01 §4.4). */
    public static final float SUPERCHARGER_DURATION_SECONDS = 5f;
    /** Duración del Camuflaje en segundos (RF-20, 01 §4.3). */
    public static final float CAMOUFLAGE_DURATION_SECONDS = 5f;

    // Héroe (AABB del personaje en casillas; el enunciado no fija tamaño)
    public static final float HERO_SIZE = 0.6f;

    // Bloques destructibles: impactos de daño 1 para romperlos (playtest)
    public static final int CRATE_HP = 3;

    // Clases de héroe (enunciado, sección 4.2)
    public static final int SHOOTER_MAX_HP = 90;
    public static final float SHOOTER_BASE_SPEED = 4.5f;
    public static final int SHOOTER_PRIMARY_DAMAGE = 10;
    public static final float SHOOTER_FIRE_RATE = 3f;
    public static final int SHOOTER_ABILITY_COOLDOWN_SECONDS = 6;

    public static final int TANK_MAX_HP = 140;
    public static final float TANK_BASE_SPEED = 3.4f;
    public static final int TANK_PRIMARY_DAMAGE = 8;
    public static final float TANK_FIRE_RATE = 2f;
    public static final int TANK_ABILITY_COOLDOWN_SECONDS = 9;

    public static final int SABOTEUR_MAX_HP = 100;
    public static final float SABOTEUR_BASE_SPEED = 4.0f;
    public static final int SABOTEUR_PRIMARY_DAMAGE = 10;
    public static final float SABOTEUR_FIRE_RATE = 2.5f;
    public static final int SABOTEUR_ABILITY_COOLDOWN_SECONDS = 10;

    // Proyectiles primarios (el enunciado no fija velocidad; balance en playtest)
    public static final float PROJECTILE_SPEED = 20f;
    public static final float PROJECTILE_SIZE = 0.18f;

    // Habilidad del Tirador (enunciado §4.2: atraviesa hasta 3 bloques, 30 daño)
    public static final int PIERCE_DAMAGE = 30;
    public static final int PIERCE_MAX_BLOCKS = 3;

    // Habilidad del Tanque (enunciado §4.2)
    public static final float SHIELD_DURATION_SECONDS = 2.5f;
    public static final int SHIELD_ABSORB = 60;
    public static final float CHARGE_DURATION_SECONDS = 0.6f;
    public static final float CHARGE_SPEED_MULT = 2.2f;

    // Habilidad del Saboteador (enunciado §4.2: hasta 3 trampas activas)
    public static final int MAX_ARTIFICIAL_WALLS = 3;
    /** Trampas explosivas activas a la vez (RF-06c, ambigüedad 4 de 01 §3). */
    public static final int TRAP_MAX_ACTIVE = 3;
    /** Radio de la explosión de una trampa, en casillas (ambig. 4). */
    public static final float TRAP_RADIUS = 1.5f;
    /** Daño de la explosión de una trampa (RF-16, ambig. 4). */
    public static final int TRAP_DAMAGE = 35;

    // Guardias de seguridad (RF-07..09, balance de 01 §4.5, diseño de 05)
    /** Guardias al inicio de la partida (01 §4.5). */
    public static final int GUARD_INITIAL_COUNT = 2;
    /** Tope de guardias vivos con el escalado (01 §4.5). */
    public static final int GUARD_MAX_COUNT = 4;
    /** Cada este intervalo entra un guardia más, hasta el tope (01 §4.5). */
    public static final float GUARD_SCALE_INTERVAL_SECONDS = 90f;
    /** HP de un guardia (05 §5: alto, para aguantar trampas y disparos). */
    public static final int GUARD_MAX_HP = 80;
    /** Velocidad de patrulla, en casillas/s (05 §2). */
    public static final float GUARD_PATROL_SPEED = 2.5f;
    /** Velocidad de persecución, en casillas/s (05 §2). */
    public static final float GUARD_CHASE_SPEED = 4.0f;
    /** Velocidad de búsqueda, en casillas/s (05 §2). */
    public static final float GUARD_SEARCH_SPEED = 3.0f;
    /** Alcance del cono de visión, en casillas (cono de 90°, 05 §3). */
    public static final float GUARD_VISION_RANGE = 5f;
    /**
     * Semiancho del cono de visión, en grados: 45° a cada lado del frente
     * dan el cono de 90° de 05 §3.
     */
    public static final float GUARD_VISION_HALF_ANGLE_DEGREES = 45f;
    /**
     * Segundos sin ver al objetivo para pasar de Persecución a Búsqueda
     * (05 §2). Nota de contradicción resuelta: 01 §4.5 dice «3 s sin verlo»
     * para entrar en Búsqueda; manda 05 (doc canónico de guardias, decisión
     * de {@code docs/PROMPT-F3.md} fase 3): CHASE→SEARCH a los 1 s y
     * SEARCH→PATROL a los 3 s. Ver {@code docs/decisiones.md}.
     */
    public static final float GUARD_LOSE_SIGHT_SECONDS = 1f;
    /** Segundos en Búsqueda sin ver para volver a Patrulla (05 §2). */
    public static final float GUARD_SEARCH_TIMEOUT_SECONDS = 3f;
    /** Cada este intervalo el guardia en Búsqueda gira la mirada un cuarto
     *  de vuelta al estar ya en la última posición conocida («gira
     *  mirando», 05 §2). */
    public static final float GUARD_SEARCH_ROTATE_SECONDS = 0.5f;
    /**
     * Cada este intervalo el guardia recalcula su ruta A*, o antes si la
     * casilla objetivo cambió (05 §4: no recalcular cada tick).
     */
    public static final float GUARD_REPATH_SECONDS = 0.4f;
    /**
     * Tolerancia (en casillas) para dar por alcanzado el centro de la
     * siguiente casilla de la ruta: al llegar a ±0.1 se avanza a la
     * siguiente (fix de 05 §6: el guardia tiembla en las esquinas si se
     * mueve «hacia la casilla» sin centro).
     */
    public static final float GUARD_ARRIVE_EPSILON = 0.1f;
    /**
     * Hitbox del guardia, en casillas: algo menor que la casilla (fix de
     * 05 §6: con una hitbox del tamaño de la casilla el guardia se queda
     * pegado a los muros al seguir la ruta).
     */
    public static final float GUARD_SIZE = 0.5f;
    /** Daño por colisión en Persecución (RF-09, 01 §4.5). */
    public static final int GUARD_CONTACT_DAMAGE = 20;
    /** Espera entre golpes del mismo guardia (05 §6: no dañar cada tick). */
    public static final float GUARD_HIT_COOLDOWN_SECONDS = 1f;
    /**
     * Invulnerabilidad mínima del héroe tras un golpe de guardia (05 §6):
     * evita que el guardia «mate de un toque» por acumulación de ticks.
     */
    public static final float GUARD_HIT_INVULN_SECONDS = 0.5f;
    /**
     * Segundos hasta que un guardia abatido reaparece en su punto de
     * patrulla (05 §5: «no se eliminan del juego»).
     */
    public static final float GUARD_RESPAWN_SECONDS = 8f;
    /**
     * Máximo de muros entre medias para que el brillo de un héroe lo
     * delate sin línea de vista (05 §3: «no más de 2 muros»).
     */
    public static final int GUARD_GLOW_WALL_LIMIT = 2;
    /** Waypoints de la ruta de patrulla, calculados desde el mapa (14 §10). */
    public static final int PATROL_WAYPOINT_COUNT = 4;
    /**
     * Distancia mínima (pasos de grafo) de un guardia adicional del
     * escalado a las celdas de las Zonas de Escape (fix de 05 §6: puntos
     * de reaparición lejos de zonas y de spawns; los spawns y el Núcleo
     * usan {@link #MAP_GUARD_MIN_SPAWN_DISTANCE} y
     * {@link #MAP_GUARD_MIN_CORE_DISTANCE}, regla R8).
     */
    public static final int MAP_GUARD_MIN_ZONE_DISTANCE = 5;

    // Mapas procedurales (plan 14; tolerancias medidas con mapgen_prototype.py)
    /** Tope de intentos del generador antes de caer al mapa de respaldo. */
    public static final int MAP_GENERATION_ATTEMPTS = 200;
    /** Diferencia máxima (pasos) de la distancia spawn → Núcleo entre jugadores (R3). */
    public static final int MAP_FAIRNESS_SPAWN_CORE = 2;
    /** Diferencia máxima (pasos) de la distancia Núcleo → zona entre jugadores (R4). */
    public static final int MAP_FAIRNESS_CORE_ZONE = 3;
    /** Fracción mínima de piso del mapa (R6). */
    public static final float MAP_FLOOR_MIN_RATIO = 0.55f;
    /** Fracción máxima de piso del mapa (R6). */
    public static final float MAP_FLOOR_MAX_RATIO = 0.85f;
    /** Distancia mínima (pasos) de un guardia a cualquier spawn (R8). */
    public static final int MAP_GUARD_MIN_SPAWN_DISTANCE = 9;
    /** Distancia mínima (pasos) de un guardia al Núcleo (R8). */
    public static final int MAP_GUARD_MIN_CORE_DISTANCE = 6;

    // ------------------------------------------------------------------
    // Mecánicas extra de F4 (doc 16; detrás de los interruptores de
    // Features — con el flag apagado nada de esto corre y el juego es el
    // exacto del PDF). Constantes nuevas documentadas: el balance existente
    // de GameConfig no se toca (decisión de F4 fase 1).
    // ------------------------------------------------------------------

    /**
     * Radio de ruido del disparo primario, en casillas por camino (doc 16
     * §M1): los guardias que estén a esta distancia de camino (muros
     * bloquean) pasan a Búsqueda hacia el punto del disparo.
     */
    public static final int NOISE_RADIUS_SHOT = 6;
    /** Radio de ruido del disparo perforante del Tirador (doc 16 §M1). */
    public static final int NOISE_RADIUS_PIERCE = 9;
    /** Radio de ruido de la embestida del Tanque (doc 16 §M1). */
    public static final int NOISE_RADIUS_CHARGE = 7;
    /** Radio de ruido de la explosión de una trampa (doc 16 §M1). */
    public static final int NOISE_RADIUS_TRAP = 10;
    /** Radio de ruido de un bloque destruido (doc 16 §M1). */
    public static final int NOISE_RADIUS_BLOCK = 5;
    /**
     * Segundos mínimos entre reacciones de un mismo guardia a ruidos (doc
     * 16 §M1: «reacciona a un ruido como máximo cada 3 s»). Evita que una
     * ráfaga de disparos lo tenga re-apuntando cada tick.
     */
    public static final float GUARD_NOISE_REACTION_COOLDOWN_SECONDS = 3f;
    /** Código de fuente del disparo primario (vía en {@code GameEventMsg}). */
    public static final int NOISE_SOURCE_SHOT = 1;
    /** Código de fuente del disparo perforante (vía en {@code GameEventMsg}). */
    public static final int NOISE_SOURCE_PIERCE = 2;
    /** Código de fuente de la embestida del Tanque (vía en {@code GameEventMsg}). */
    public static final int NOISE_SOURCE_CHARGE = 3;
    /** Código de fuente de la explosión de trampa (vía en {@code GameEventMsg}). */
    public static final int NOISE_SOURCE_TRAP = 4;
    /** Código de fuente de un bloque destruido (vía en {@code GameEventMsg}). */
    public static final int NOISE_SOURCE_BLOCK = 5;

    /** Segundos de reloj de mundo hasta la primera sobrecarga (doc 16 §M2). */
    public static final float SURGE_FIRST_SECONDS = 60f;
    /** Intervalo entre sobrecargas sucesivas (doc 16 §M2). */
    public static final float SURGE_INTERVAL_SECONDS = 75f;
    /** Máximo de sobrecargas por partida (doc 16 §M2). */
    public static final int SURGE_MAX_PER_MATCH = 4;
    /** Segundos de aviso previo (banner + luz roja + sirena, doc 16 §M2). */
    public static final float SURGE_WARNING_SECONDS = 5f;
    /** Cristales de la ráfaga de una sobrecarga (doc 16 §M2: no cuentan
     *  para el tope de cristales sueltos — {@code Crystal.isSurge()}). */
    public static final int SURGE_BURST_CRYSTALS = 4;
    /**
     * Total mínimo (depositados + unidades de peso cargadas) para que un
     * héroe sea marcado como líder (F4 M4, doc 16 §M4): los demás ven una
     * flecha pulsante hacia él y él el ícono «Marcado». El playtest puede
     * subirlo a 8 si la partida se vuelve una persecución injusta (doc 16
     * §M4); con el flag {@code leaderMark} apagado no se usa.
     */
    public static final int LEADER_MARK_TOTAL = 6;

    /**
     * Distancia del salto corto (M9, doc 16 §M9), en casillas y <b>sin
     * peso</b>: la distancia real es esta base multiplicada por el factor
     * de velocidad con peso ({@code 1 / (1 + coef * n)}, «más corto cuanto
     * más peso lleves»). Con el flag {@code dash} apagado no se usa.
     */
    public static final float DASH_DISTANCE_TILES = 2.5f;
    /**
     * Duración del salto corto (M9, doc 16 §M9): la velocidad del dash es
     * {@link #DASH_DISTANCE_TILES} / esta duración casillas por segundo.
     */
    public static final float DASH_DURATION_SECONDS = 0.15f;
    /**
     * Enfriamiento del salto corto (M9, doc 16 §M9). El mutador TURBO lo
     * acorta con su {@code cooldownMul()} (acorta «cadencia y cooldowns»,
     * igual que el disparo y la habilidad); con {@code Mutator#NONE} vale
     * 4 s exactos. El playtest puede subirlo a 6 s si escapar de los
     * guardias se vuelve trivial (doc 16 §M9).
     */
    public static final float DASH_COOLDOWN_SECONDS = 4f;

    // ------------------------------------------------------------------
    // M6 barriles explosivos (doc 16 §M6, F4 fase 9): detrás del
    // interruptor Features.barrels; con el flag apagado el World convierte
    // los barriles del generador en bloques comunes (el juego exacto del
    // PDF no los ve).
    // ------------------------------------------------------------------

    /** HP de un barril explosivo: detonó con el primer impacto (doc 16 §M6). */
    public static final int BARREL_HP = 1;
    /**
     * Daño de la explosión de un barril (doc 16 §M6: «30 de daño en radio
     * 1.5»). Afecta a todos los vivos del radio, <b>incluido quien lo
     * rompió</b>.
     */
    public static final int BARREL_DAMAGE = 30;
    /** Radio de la explosión de un barril, en casillas (doc 16 §M6). */
    public static final float BARREL_RADIUS = 1.5f;
    /**
     * Retraso de la cadena entre barriles (doc 16 §M6: «cadena con 0.2 s de
     * retraso para que se vea»): un barril vecino no explota en el mismo
     * tick, sino este intervalo después.
     */
    public static final float BARREL_CHAIN_DELAY_SECONDS = 0.2f;

    // ------------------------------------------------------------------
    // M7 guardias con variedad (doc 16 §M7, F4 fase 9): detrás del
    // interruptor Features.guardVariety. Sabueso: subclase de Guard sin
    // visión (detecta por ruido y brillo). Cámara: fija en un muro, cono
    // giratorio que alerta a los guardias cercanos.
    // ------------------------------------------------------------------

    /** HP del sabueso: poco, muere antes que un guardia (doc 16 §M7: «40»). */
    public static final int SABUESO_MAX_HP = 40;
    /** Velocidad de persecución del sabueso, en casillas/s (doc 16 §M7: «5.0»). */
    public static final float SABUESO_CHASE_SPEED = 5.0f;
    /** Daño por contacto del sabueso (doc 16 §M7: «daño 15»). */
    public static final int SABUESO_CONTACT_DAMAGE = 15;
    /**
     * Multiplicador del radio de detección del sabueso (doc 16 §M7:
     * «detecta por ruido y por brillo con radio ×1.5»): aplica al radio de
     * oídos (BFS por camino de {@link ve.ucab.crystalheist.World#emitNoise})
     * y al radio de brillo del héroe; el límite de muros del brillo ({@link
     * #GUARD_GLOW_WALL_LIMIT}) no cambia.
     */
    public static final float SABUESO_SENSE_RADIUS_MUL = 1.5f;
    /**
     * Segundos de reloj de mundo hasta que el escalado suelta sabuesos
     * (doc 16 §M7: «aparece pasados los 3 min»). El escalado respeta el
     * intervalo de siempre ({@link #GUARD_SCALE_INTERVAL_SECONDS}): los
     * guardias que entran a partir de este reloj son sabuesos.
     */
    public static final float SABUESO_AFTER_SECONDS = 180f;
    /** Alcance del cono de la cámara, en casillas (doc 16 §M7: «7 casillas»). */
    public static final int CAMERA_RANGE = 7;
    /**
     * Semiancho del cono de la cámara, en grados: 60° a cada lado del eje
     * dan el cono de 120° de doc 16 §M7.
     */
    public static final float CAMERA_CONE_HALF_ANGLE_DEGREES = 60f;
    /**
     * Velocidad de giro del cono de la cámara, en grados por segundo (doc
     * 16 §M7: «que gira»; el valor lo fija F4 fase 9: una vuelta completa
     * en 6 s).
     */
    public static final float CAMERA_ROTATE_SPEED_DEGREES = 60f;
    /**
     * Segundos entre detecciones de la misma cámara (decisión de F4 fase
     * 9, no está en el doc): sin espera, un héroe dentro del cono re-alerta
     * a los guardias cada tick.
     */
    public static final float CAMERA_ALERT_COOLDOWN_SECONDS = 5f;
    /**
     * Máximo de guardias alertados por una detección de cámara (doc
     * 16 §M7: «los 2 más cercanos»). Valor de balance (regla 3 de
     * {@code AGENTS.md}: los números viven en {@code GameConfig}).
     */
    public static final int CAMERA_ALERT_LIMIT = 2;

    /**
     * Velocidad efectiva de un héroe con cristales en el inventario:
     * {@code base / (1 + coef * n)}. Con 10 cristales queda al 40 %.
     *
     * @param baseSpeed velocidad base en casillas/segundo
     * @param crystals cristales en el inventario (>= 0)
     * @return velocidad efectiva en casillas/segundo
     */
    public static float effectiveSpeed(float baseSpeed, int crystals) {
        return effectiveSpeed(baseSpeed, crystals, WEIGHT_COEFFICIENT);
    }

    /**
     * Velocidad efectiva con un coeficiente de peso propio: con Propulsor
     * activo el coeficiente baja a {@link #BOOSTER_WEIGHT_COEFFICIENT}
     * (01 §4.3); el +25 % de velocidad lo aporta {@link
     * ve.ucab.crystalheist.hero.Hero#speedMultiplier()}, no esta fórmula.
     *
     * @param baseSpeed velocidad base en casillas/segundo
     * @param crystals  cristales en el inventario (>= 0)
     * @param coef      coeficiente de peso (0,15 normal; 0,075 con propulsor)
     * @return velocidad efectiva en casillas/segundo
     */
    public static float effectiveSpeed(float baseSpeed, int crystals, float coef) {
        return baseSpeed / (1f + coef * crystals);
    }

    /**
     * Radio de brillo visible (en casillas) para un héroe con cristales en el
     * inventario: {@code 1.5 + 0.35 * n}. El brillo delata al jugador.
     *
     * @param crystals cristales en el inventario (>= 0)
     * @return radio de brillo en casillas
     */
    public static float glowRadius(int crystals) {
        return GLOW_BASE + GLOW_PER_CRYSTAL * crystals;
    }

    /**
     * Radio de detección de los guardias (en casillas) para un héroe con
     * cristales en el inventario: {@code 4.0 + 0.5 * n}.
     *
     * @param crystals cristales en el inventario (>= 0)
     * @return radio de detección en casillas
     */
    public static float detectRadius(int crystals) {
        return DETECT_BASE + DETECT_PER_CRYSTAL * crystals;
    }
}

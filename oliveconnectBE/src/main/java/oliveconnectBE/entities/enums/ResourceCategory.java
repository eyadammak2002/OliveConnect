package oliveconnectBE.entities.enums;

/** Catégorie (clé de partition) de la table polymorphe {@code resources}. */
public enum ResourceCategory {
    TRACTOR,
    BENNE,
    WORKER,
    EQUIPMENT,
    /** Pressoir (moulin) de destination des tournées ; capacité journalière dans les attributs. */
    PRESSOIR
}

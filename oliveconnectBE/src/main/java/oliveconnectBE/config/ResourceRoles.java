package oliveconnectBE.config;

/**
 * Règles d'accès du module Resources & Analytics (une seule source de vérité).
 * Si l'équipe change les rôles, on modifie uniquement ce fichier.
 *
 * MANAGE      : gérer les ressources (créer, modifier, supprimer, approvisionner) :
 *               responsable logistique et administrateur.
 * READ        : consulter les ressources : MANAGE + responsable de collecte.
 * ASSIGN      : constituer les tournées et affecter les ressources : responsable de collecte uniquement.
 * MILL_MANAGE : gérer la fiche d'un pressoir : admin et responsable du pressoir.
 * MILL_OPERATE: enregistrer les réceptions et communiquer la capacité : responsable du pressoir uniquement.
 * MILL_READ   : consulter pressoirs, capacité et réceptions : admin, responsable du pressoir, responsable de collecte.
 */
public final class ResourceRoles {

    public static final String MANAGE = "hasAnyRole('ADMIN','LOGISTICS_MANAGER')";
    public static final String READ = "hasAnyRole('ADMIN','LOGISTICS_MANAGER','COLLECTION_MANAGER')";
    public static final String ASSIGN = "hasRole('COLLECTION_MANAGER')";

    public static final String MILL_MANAGE = "hasAnyRole('ADMIN','MILL_MANAGER')";
    public static final String MILL_OPERATE = "hasRole('MILL_MANAGER')";
    public static final String MILL_READ = "hasAnyRole('ADMIN','MILL_MANAGER','COLLECTION_MANAGER')";

    private ResourceRoles() { }
}
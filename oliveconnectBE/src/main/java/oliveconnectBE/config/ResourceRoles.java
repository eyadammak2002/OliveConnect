package oliveconnectBE.config;

/**
 * Règles d'accès du module Resources & Analytics (une seule source de vérité).
 * Si l'équipe change les rôles, on modifie uniquement ce fichier.
 *
 * MANAGE : gérer les ressources (créer, modifier, supprimer, approvisionner) :
 *          responsable logistique et administrateur.
 * READ   : consulter les ressources : MANAGE + responsable de collecte.
 * ASSIGN : constituer les tournées et affecter les ressources : responsable de collecte uniquement.
 */
public final class ResourceRoles {

    public static final String MANAGE = "hasAnyRole('ADMIN','LOGISTICS_MANAGER')";
    public static final String READ = "hasAnyRole('ADMIN','LOGISTICS_MANAGER','COLLECTION_MANAGER')";
    public static final String ASSIGN = "hasRole('COLLECTION_MANAGER')";

    private ResourceRoles() { }
}

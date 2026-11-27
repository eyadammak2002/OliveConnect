package oliveconnectBE.config;

/**
 * Règles d'accès du module Resources & Analytics (une seule source de vérité).
 * Si l'équipe change les rôles, on modifie uniquement ce fichier.
 *
 * MANAGE : gérer les ressources (créer, modifier, supprimer) : responsable logistique et administrateur.
 * READ   : consulter les ressources : MANAGE + responsable de collecte + chef d'équipe affecté aux tournées.
 */
public final class ResourceRoles {

    public static final String MANAGE = "hasAnyRole('ADMIN','LOGISTICS_MANAGER')";
    public static final String READ = "hasAnyRole('ADMIN','LOGISTICS_MANAGER','COLLECTION_MANAGER','TEAM_LEADER')";

    private ResourceRoles() { }
}

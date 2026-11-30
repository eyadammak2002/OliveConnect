export interface NotificationItem {
  id: string;
  userId: string;
  title: string;
  message: string;
  type: string;
  referenceId: string | null;
  isRead: boolean;
  createdAt: string;
  /** Page à ouvrir au clic, calculée par le serveur pour le rôle du destinataire (ex. /pressoirs?tour=…). */
  targetRoute?: string | null;
  /** Objet métier concerné (TOUR, RECEIPT, INCIDENT, MILL…) et son identifiant. */
  entityType?: string | null;
  entityId?: string | null;
}
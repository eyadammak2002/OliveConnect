/**
 * DONNÉES DE DÉMONSTRATION — coopérative oléicole de la région de Sfax.
 * Fichier volontairement isolé : aucune donnée réelle (API) n'y transite.
 * Les dates sont calculées relativement à "aujourd'hui" pour rester cohérentes.
 */
import { TeamLeaderDataset } from '../team-leader.model';

const at = (dayOffset: number, hh: number, mm = 0): string => {
  const d = new Date();
  d.setDate(d.getDate() + dayOffset);
  d.setHours(hh, mm, 0, 0);
  return d.toISOString();
};

export function buildDemoDataset(leaderName: string): TeamLeaderDataset {
  const me = leaderName || 'Chef d’équipe';
  return {
    collectionPoints: [
      { id: 'cp1', name: 'Point de collecte – Sakiet Ezzit', lat: 34.8008, lng: 10.7418 },
      { id: 'cp2', name: 'Pressoir coopératif – Agareb', lat: 34.7392, lng: 10.5265 },
    ],
    orchards: [
      { id: 'o1', name: 'Verger El Amra', farmer: 'Mohamed Ben Salah', location: 'El Amra, Sfax', areaHa: 12.5, variety: 'Chemlali', maturity: 'Optimale', estimatedKg: 9800, harvestedKg: 6400, status: 'IN_PROGRESS', tourId: 't1', lat: 34.9526, lng: 10.8836 },
      { id: 'o2', name: 'Verger Agareb', farmer: 'Slim Trabelsi', location: 'Agareb, Sfax', areaHa: 8.2, variety: 'Chemlali', maturity: 'Optimale', estimatedKg: 6200, harvestedKg: 6150, status: 'HARVESTED', tourId: 't1', lat: 34.7392, lng: 10.5265 },
      { id: 'o3', name: 'Verger Chihia', farmer: 'Fatma Jebali', location: 'Chihia, Sfax', areaHa: 5.4, variety: 'Chétoui', maturity: 'Avancée', estimatedKg: 4100, harvestedKg: 0, status: 'TO_HARVEST', tourId: 't1', lat: 34.7892, lng: 10.7015 },
      { id: 'o4', name: 'Verger Sakiet Ezzit', farmer: 'Hichem Mnif', location: 'Sakiet Ezzit, Sfax', areaHa: 9.1, variety: 'Chemlali', maturity: 'Moyenne', estimatedKg: 7300, harvestedKg: 2100, status: 'PARTIAL', tourId: 't1', lat: 34.8008, lng: 10.7518 },
      { id: 'o5', name: 'Verger Mahrès', farmer: 'Ahmed Zouari', location: 'Mahrès, Sfax', areaHa: 15.0, variety: 'Chemlali', maturity: 'Optimale', estimatedKg: 11800, harvestedKg: 0, status: 'TO_HARVEST', tourId: 't2', lat: 34.5228, lng: 10.4993 },
      { id: 'o6', name: 'Verger Jebeniana', farmer: 'Leila Chaabane', location: 'Jebeniana, Sfax', areaHa: 6.8, variety: 'Zalmati', maturity: 'Faible', estimatedKg: 5200, harvestedKg: 0, status: 'TO_HARVEST', tourId: 't2', lat: 35.0354, lng: 10.9142 },
      { id: 'o7', name: 'Verger Skhira', farmer: 'Rached Gharbi', location: 'La Skhira, Gabès', areaHa: 7.6, variety: 'Chemlali', maturity: 'Optimale', estimatedKg: 5900, harvestedKg: 5900, status: 'HARVESTED', tourId: 't0', lat: 34.2995, lng: 10.0715 },
    ],
    tours: [
      { id: 't1', reference: 'TRN-2026-0142', startsAt: at(0, 7, 30), orchardIds: ['o1', 'o2', 'o3', 'o4'], status: 'IN_PROGRESS', dailyTargetKg: 16000, assignedTo: me },
      { id: 't2', reference: 'TRN-2026-0145', startsAt: at(1, 7, 0), orchardIds: ['o5', 'o6'], status: 'PENDING', dailyTargetKg: 14000, assignedTo: me },
      { id: 't0', reference: 'TRN-2026-0138', startsAt: at(-3, 7, 30), orchardIds: ['o7'], status: 'COMPLETED', dailyTargetKg: 6000, assignedTo: me },
    ],
    crew: [
      { id: 'w1', firstName: 'Khaled', lastName: 'Ben Ammar', role: 'Cueilleur', availability: 'Affecté', presence: 'PRESENT', hoursWorked: 6.5, tourId: 't1' },
      { id: 'w2', firstName: 'Nabil', lastName: 'Rekik', role: 'Cueilleur', availability: 'Affecté', presence: 'PRESENT', hoursWorked: 6.5, tourId: 't1' },
      { id: 'w3', firstName: 'Souad', lastName: 'Karray', role: 'Trieuse', availability: 'Affecté', presence: 'PRESENT', hoursWorked: 6, tourId: 't1' },
      { id: 'w4', firstName: 'Walid', lastName: 'Hamdi', role: 'Conducteur de tracteur', availability: 'Affecté', presence: 'PRESENT', hoursWorked: 7, tourId: 't1' },
      { id: 'w5', firstName: 'Imen', lastName: 'Bouaziz', role: 'Cueilleuse', availability: 'Indisponible', presence: 'ABSENT', hoursWorked: 0, tourId: 't1', issue: 'Absence justifiée (maladie)' },
      { id: 'w6', firstName: 'Anis', lastName: 'Fourati', role: 'Cueilleur', availability: 'Affecté', presence: 'PRESENT', hoursWorked: 6.5, tourId: 't1' },
      { id: 'w7', firstName: 'Rim', lastName: 'Sellami', role: 'Cueilleuse', availability: 'Disponible', presence: 'UNKNOWN', hoursWorked: 0, tourId: 't2' },
      { id: 'w8', firstName: 'Mehdi', lastName: 'Ayadi', role: 'Cueilleur', availability: 'Disponible', presence: 'UNKNOWN', hoursWorked: 0, tourId: 't2' },
      { id: 'w9', firstName: 'Hatem', lastName: 'Tlili', role: 'Conducteur de tracteur', availability: 'Disponible', presence: 'UNKNOWN', hoursWorked: 0, tourId: 't2' },
    ],
    alerts: [
      { id: 'a1', type: 'Panne d’équipement', orchardId: 'o4', at: at(0, 9, 15), description: 'Un peigne vibrant est hors service, la cadence est réduite de moitié.', priority: 'Moyenne', state: 'Transmise' },
      { id: 'a2', type: 'Pluie', orchardId: 'o3', at: at(-1, 16, 40), description: 'Pluie annoncée en fin de journée : risque pour la récolte du verger Chihia.', priority: 'Haute', state: 'En traitement' },
      { id: 'a3', type: 'Problème d’accès au verger', orchardId: 'o6', at: at(-2, 11, 5), description: 'Piste d’accès endommagée, tracteur impossible à faire passer.', priority: 'Basse', state: 'Résolue' },
    ],
    operations: [
      { id: 'h1', at: at(0, 8, 45), tourId: 't1', tourRef: 'TRN-2026-0142', orchardId: 'o2', orchardName: 'Verger Agareb', quantityKg: 3150, workers: 8, equipment: ['Peignes vibrants', 'Filets de récolte'], observations: 'Bon rendement, olives saines.', statusAfter: 'HARVESTED', author: me },
      { id: 'h2', at: at(0, 10, 30), tourId: 't1', tourRef: 'TRN-2026-0142', orchardId: 'o1', orchardName: 'Verger El Amra', quantityKg: 3200, workers: 9, equipment: ['Peignes vibrants', 'Caisses ajourées'], observations: 'Récolte en cours, parcelles nord terminées.', statusAfter: 'IN_PROGRESS', author: me },
      { id: 'h3', at: at(0, 11, 20), tourId: 't1', tourRef: 'TRN-2026-0142', orchardId: 'o4', orchardName: 'Verger Sakiet Ezzit', quantityKg: 2100, workers: 6, equipment: ['Gaules', 'Bâches'], observations: 'Panne de matériel, récolte partielle.', statusAfter: 'PARTIAL', author: me },
      { id: 'h4', at: at(-1, 9, 10), tourId: 't1', tourRef: 'TRN-2026-0142', orchardId: 'o2', orchardName: 'Verger Agareb', quantityKg: 3000, workers: 8, equipment: ['Peignes vibrants'], observations: 'Première journée.', statusAfter: 'IN_PROGRESS', author: me },
      { id: 'h5', at: at(-1, 14, 0), tourId: 't1', tourRef: 'TRN-2026-0142', orchardId: 'o1', orchardName: 'Verger El Amra', quantityKg: 3200, workers: 9, equipment: ['Filets de récolte', 'Échelles'], observations: '', statusAfter: 'IN_PROGRESS', author: me },
      { id: 'h6', at: at(-3, 15, 30), tourId: 't0', tourRef: 'TRN-2026-0138', orchardId: 'o7', orchardName: 'Verger Skhira', quantityKg: 5900, workers: 10, equipment: ['Peignes vibrants', 'Tracteur', 'Benne'], observations: 'Verger terminé, livraison au pressoir confirmée.', statusAfter: 'HARVESTED', author: me },
    ],
    notifications: [
      { id: 'n1', kind: 'tour-assigned', title: 'Nouvelle tournée affectée', message: 'TRN-2026-0145 (Mahrès, Jebeniana) vous est affectée pour demain.', at: at(0, 6, 50), read: false },
      { id: 'n2', kind: 'alert', title: 'Nouvelle alerte terrain', message: 'Alerte « Panne d’équipement » signalée sur le verger Sakiet Ezzit.', at: at(0, 9, 16), read: false },
      { id: 'n3', kind: 'priority', title: 'Priorité modifiée', message: 'Le verger Chihia passe en priorité haute (pluie annoncée).', at: at(-1, 17, 0), read: false },
      { id: 'n4', kind: 'receipt', title: 'Réception confirmée', message: 'Le pressoir a confirmé la réception de 5 900 kg (Verger Skhira).', at: at(-3, 18, 20), read: true },
      { id: 'n5', kind: 'tour-changed', title: 'Tournée modifiée', message: 'L’horaire de TRN-2026-0142 est avancé à 07:30.', at: at(-2, 12, 0), read: true },
      { id: 'n6', kind: 'tour-cancelled', title: 'Tournée annulée', message: 'TRN-2026-0131 a été annulée par le responsable de collecte.', at: at(-6, 8, 0), read: true },
    ],
  };
}

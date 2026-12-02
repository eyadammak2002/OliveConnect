/**
 * Dictionnaire français : langue par défaut et de repli, chargé au démarrage.
 * L'anglais (dictionaries-en.ts) est chargé à la demande, dans un fichier séparé, pour alléger le chargement initial.
 * Les deux langues ont exactement les mêmes clés (vérifié par i18n.spec.ts). Un fichier JSON par fonctionnalité.
 */
import frCore from './fr/core.json';
import frNav from './fr/nav.json';
import frAuth from './fr/auth.json';
import frStats from './fr/stats.json';
import frCharts from './fr/charts.json';
import frActivity from './fr/activity.json';
import frAdmindash from './fr/adminDash.json';
import frUsers from './fr/users.json';
import frMap from './fr/map.json';
import frMonitoring from './fr/monitoring.json';
import frSupervision from './fr/supervision.json';
import frMill from './fr/mill.json';
import frPressoirs from './fr/pressoirs.json';
import frNotif from './fr/notif.json';
import frVarieties from './fr/varieties.json';
import frFarmers from './fr/farmers.json';
import frCmdash from './fr/cmDash.json';
import frRequests from './fr/requests.json';
import frPlanner from './fr/planner.json';
import frTourspage from './fr/toursPage.json';
import frFarmdash from './fr/farmDash.json';
import frOrchards from './fr/orchards.json';
import frWeather from './fr/weather.json';
import frDiagnosis from './fr/diagnosis.json';
import frRes from './fr/res.json';
import frTl from './fr/tl.json';
import frPub from './fr/pub.json';
import frCoop from './fr/coop.json';
// @i18n-imports

export type Dictionary = Record<string, unknown>;

export function mergeDictionaries(parts: Dictionary[]): Dictionary {
  return Object.assign({}, ...parts);
}

export const FR_DICTIONARY: Dictionary = mergeDictionaries([
  frCore,
  frNav,
  frAuth,
  frStats,
  frCharts,
  frActivity,
  frAdmindash,
  frUsers,
  frMap,
  frMonitoring,
  frSupervision,
  frMill,
  frPressoirs,
  frNotif,
  frVarieties,
  frFarmers,
  frCmdash,
  frRequests,
  frPlanner,
  frTourspage,
  frFarmdash,
  frOrchards,
  frWeather,
  frDiagnosis,
  frRes,
  frTl,
  frPub,
  frCoop,
  // @i18n-fr
]);

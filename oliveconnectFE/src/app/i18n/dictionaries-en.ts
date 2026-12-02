/** Dictionnaire anglais, chargé à la demande (import dynamique) par i18n.service.ts. */
import { Dictionary, mergeDictionaries } from './dictionaries';
import enCore from './en/core.json';
import enNav from './en/nav.json';
import enAuth from './en/auth.json';
import enStats from './en/stats.json';
import enCharts from './en/charts.json';
import enActivity from './en/activity.json';
import enAdmindash from './en/adminDash.json';
import enUsers from './en/users.json';
import enMap from './en/map.json';
import enMonitoring from './en/monitoring.json';
import enSupervision from './en/supervision.json';
import enMill from './en/mill.json';
import enPressoirs from './en/pressoirs.json';
import enNotif from './en/notif.json';
import enVarieties from './en/varieties.json';
import enFarmers from './en/farmers.json';
import enCmdash from './en/cmDash.json';
import enRequests from './en/requests.json';
import enPlanner from './en/planner.json';
import enTourspage from './en/toursPage.json';
import enFarmdash from './en/farmDash.json';
import enOrchards from './en/orchards.json';
import enWeather from './en/weather.json';
import enDiagnosis from './en/diagnosis.json';
import enRes from './en/res.json';
import enTl from './en/tl.json';
import enPub from './en/pub.json';
import enCoop from './en/coop.json';
// @i18n-imports

export const EN_DICTIONARY: Dictionary = mergeDictionaries([
  enCore,
  enNav,
  enAuth,
  enStats,
  enCharts,
  enActivity,
  enAdmindash,
  enUsers,
  enMap,
  enMonitoring,
  enSupervision,
  enMill,
  enPressoirs,
  enNotif,
  enVarieties,
  enFarmers,
  enCmdash,
  enRequests,
  enPlanner,
  enTourspage,
  enFarmdash,
  enOrchards,
  enWeather,
  enDiagnosis,
  enRes,
  enTl,
  enPub,
  enCoop,
  // @i18n-en
]);

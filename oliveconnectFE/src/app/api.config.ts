/**
 * URL du backend Spring Boot.
 * - En local (ng serve sur localhost) : http://localhost:8080
 * - En production (Vercel) : le service Render.
 *   Si le nom du service Render est différent, modifier PROD_API_URL.
 */
const PROD_API_URL = 'https://oliveconnect-api.onrender.com';

const isLocal =
  typeof window === 'undefined' ||
  ['localhost', '127.0.0.1'].includes(window.location.hostname);

export const API_BASE_URL = isLocal ? 'http://localhost:8080' : PROD_API_URL;

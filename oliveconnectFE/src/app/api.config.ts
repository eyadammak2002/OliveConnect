/**
 * URL du backend Spring Boot.
 * - En local (ng serve sur localhost) : http://localhost:8080
 * - Via la passerelle Nginx (https://oliveconnect-gateway.onrender.com) : URL relative ''
 *   -> les appels partent vers /api/... et /ws sur la passerelle, qui les relaie au backend
 *   (rate limiting, cache, gzip, en-têtes de sécurité ; plus de CORS).
 * - Accès direct au site Vercel (*.vercel.app) : appel direct du service Render,
 *   car Vercel ne sait pas relayer /api.
 */
const RENDER_API_URL = 'https://oliveconnect-api.onrender.com';

const host = typeof window === 'undefined' ? 'localhost' : window.location.hostname;

export const API_BASE_URL = ['localhost', '127.0.0.1'].includes(host)
  ? 'http://localhost:8080'
  : host.endsWith('.vercel.app')
    ? RENDER_API_URL
    : '';

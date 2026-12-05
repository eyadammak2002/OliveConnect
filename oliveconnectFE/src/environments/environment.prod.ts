import { API_BASE_URL } from '../app/api.config';

// Production : l'URL du backend dépend de l'adresse par laquelle le site est ouvert (voir api.config.ts)
//  - passerelle Nginx (oliveconnect-gateway.onrender.com) : URL relative '' -> pas de CORS
//  - site Vercel (*.vercel.app) : appel direct du service Render, car Vercel ne relaie pas /api
export const environment = {
  production: true,
  apiUrl: API_BASE_URL,
};

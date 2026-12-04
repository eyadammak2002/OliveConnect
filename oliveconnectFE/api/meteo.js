/**
 * Relais météo (fonction serverless Vercel) : appelle Open-Meteo depuis Vercel.
 *
 * Pourquoi une fonction et pas un simple "rewrite" ? Un rewrite Vercel transmet l'IP du client
 * (le backend sur Render) dans X-Forwarded-For, et Open-Meteo compte son quota gratuit sur cette IP,
 * partagée avec d'autres applications Render -> 429 "Daily API request limit exceeded".
 * Ici, Vercel fait une requête neuve : le quota est compté sur l'IP de Vercel.
 *
 * Utilisé par le backend : WEATHER_API_URL=https://olive-connect.vercel.app/meteo/v1/forecast
 */
const OPEN_METEO = 'https://api.open-meteo.com/v1/forecast';

module.exports = async (req, res) => {
  const queryStart = req.url.indexOf('?');
  const query = queryStart >= 0 ? req.url.slice(queryStart) : '';
  try {
    const upstream = await fetch(OPEN_METEO + query, {
      headers: { 'User-Agent': 'OliveConnect/1.0 (cooperative oleicole)' },
    });
    const body = await upstream.text();
    res.statusCode = upstream.status;
    res.setHeader('Content-Type', upstream.headers.get('content-type') || 'application/json');
    // Cache CDN Vercel 15 min : mêmes coordonnées = pas de nouvel appel à Open-Meteo
    if (upstream.ok) res.setHeader('Cache-Control', 'public, s-maxage=900, stale-while-revalidate=300');
    res.end(body);
  } catch (error) {
    res.statusCode = 502;
    res.setHeader('Content-Type', 'application/json');
    res.end(JSON.stringify({ error: true, reason: 'Open-Meteo injoignable depuis le relais.' }));
  }
};

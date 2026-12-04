// Production : URLs relatives -> les appels passent par la passerelle Nginx
// (https://oliveconnect-gateway.onrender.com/api/...), donc pas de CORS.
export const environment = {
  production: true,
  apiUrl: '',
};

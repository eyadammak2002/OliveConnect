package oliveconnectBE.events;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Ouvre un périmètre d'action par requête API et l'émet à la fin, uniquement si la requête a réussi :
 * les notifications sont ainsi créées après la validation de l'action métier.
 */
@Component
public class ActionScopeInterceptor implements HandlerInterceptor {

    private final ActionScope scope;
    private final ActionScopeFlusher flusher;

    public ActionScopeInterceptor(ActionScope scope, ActionScopeFlusher flusher) {
        this.scope = scope;
        this.flusher = flusher;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        scope.begin();
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                                Exception ex) {
        flusher.complete(ex == null && response.getStatus() < 400);
    }
}

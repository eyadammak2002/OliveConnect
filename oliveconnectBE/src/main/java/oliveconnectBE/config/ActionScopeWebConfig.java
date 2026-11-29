package oliveconnectBE.config;

import oliveconnectBE.events.ActionScopeInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class ActionScopeWebConfig implements WebMvcConfigurer {

    private final ActionScopeInterceptor interceptor;

    public ActionScopeWebConfig(ActionScopeInterceptor interceptor) {
        this.interceptor = interceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(interceptor).addPathPatterns("/api/**");
    }
}

package com.misgastos.config;

import com.misgastos.service.ControlPermisos;
import com.misgastos.service.RequierePermiso;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.aop.Advisor;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotationUtils;

/**
 * Comprueba {@link RequierePermiso} antes de cada operación de los servicios (DEC-075). Usa los mismos
 * proxies que ya crea Spring para {@code @Transactional}, sin dependencias nuevas, y va antes de abrir
 * la transacción: así una operación negada no toca ninguna fila y el intento sí queda anotado.
 */
@Configuration(proxyBeanMethods = false)
@Role(BeanDefinition.ROLE_INFRASTRUCTURE)
public class PermisosConfig {

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static Advisor revisionDePermisos(ObjectProvider<ControlPermisos> control) {
        DefaultPointcutAdvisor revision = new DefaultPointcutAdvisor(
                AnnotationMatchingPointcut.forMethodAnnotation(RequierePermiso.class), new Revision(control));
        revision.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return revision;
    }

    private static final class Revision implements MethodInterceptor {

        /** true mientras este hilo ejecuta una operación ya autorizada: lo que ella llame no se revisa otra vez. */
        private final ThreadLocal<Boolean> autorizada = new ThreadLocal<>();
        private final ObjectProvider<ControlPermisos> control;

        private Revision(ObjectProvider<ControlPermisos> control) {
            this.control = control;
        }

        @Override
        public Object invoke(MethodInvocation llamada) throws Throwable {
            if (Boolean.TRUE.equals(autorizada.get())) {
                return llamada.proceed();
            }
            RequierePermiso permiso = AnnotationUtils.findAnnotation(llamada.getMethod(), RequierePermiso.class);
            if (permiso != null) {
                control.getObject().exigir(nombre(llamada), permiso.soloAdministrador(), permiso.value());
            }
            autorizada.set(Boolean.TRUE);
            try {
                return llamada.proceed();
            } finally {
                autorizada.remove();
            }
        }

        private static String nombre(MethodInvocation llamada) {
            return llamada.getMethod().getDeclaringClass().getSimpleName().replace("Service", "")
                    + "." + llamada.getMethod().getName();
        }
    }
}

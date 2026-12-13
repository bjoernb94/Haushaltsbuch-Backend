package de.bochmann.haushaltsbuch.shared.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodParameter;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;
import java.util.UUID;

/**
 * Löst {@link NutzerId}-Parameter auf. Anonyme Anfragen erreichen die Controller nicht (SecurityConfig); fehlt die ID
 * trotzdem, hat das Token kein gültiges {@code sub}. Die {@link InsufficientAuthenticationException} wird wie im Entry
 * Point zu 401 {@code NICHT_ANGEMELDET} ({@code FehlerBehandlung}).
 */
@Configuration(proxyBeanMethods = false)
class NutzerIdResolver implements HandlerMethodArgumentResolver, WebMvcConfigurer {

	@Override
	public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
		resolvers.add(this);
	}

	@Override
	public boolean supportsParameter(MethodParameter parameter) {
		return parameter.hasParameterAnnotation(NutzerId.class) && parameter.getParameterType() == UUID.class;
	}

	@Override
	public UUID resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
			NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
		return AngemeldeterNutzer.id(SecurityContextHolder.getContext().getAuthentication())
				.orElseThrow(() -> new InsufficientAuthenticationException("Login token has no valid sub."));
	}

}

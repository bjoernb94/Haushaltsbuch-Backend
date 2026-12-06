package de.bochmann.haushaltsbuch;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcProperties;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;

/**
 * MockMvc baut sein eigenes {@code DispatcherServlet} und übernimmt dabei nicht alle Einstellungen unter
 * {@code spring.mvc.*}, die Boot im Betrieb anwendet. Hier ergänzt, was Tests prüfen: ohne
 * {@code publish-request-handled-events} holt das Servlet nach jedem Request die Session (#217).
 */
@TestConfiguration(proxyBeanMethods = false)
class MockMvcWieImBetrieb {

	@Bean
	MockMvcBuilderCustomizer dispatcherServletWieImBetrieb(WebMvcProperties webMvc) {
		return builder -> builder.addDispatcherServletCustomizer(
				servlet -> servlet.setPublishEvents(webMvc.isPublishRequestHandledEvents()));
	}

}

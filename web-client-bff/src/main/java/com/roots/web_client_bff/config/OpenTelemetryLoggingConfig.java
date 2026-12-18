package com.roots.web_client_bff.config;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.logback.appender.v1_0.OpenTelemetryAppender;

public class OpenTelemetryLoggingConfig {
	@Bean
	ApplicationListener<ApplicationReadyEvent> openTelemetryAppenderInstaller
			(OpenTelemetry openTelemetry) {
		return event -> OpenTelemetryAppender.install(openTelemetry);
	}
}

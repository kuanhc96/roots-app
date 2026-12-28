package com.roots.gateway_server.component;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.roots.gateway_server.util.HeaderUtil;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

@Slf4j
@Order(1)
@Component
public class RequestLoggingFilter implements GlobalFilter {
	private static final String CLIENT_REGISTRATION_ID_HEADER = "X-Client-Registration-Id";

	@Override
	public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
		long startTimeMillis = System.currentTimeMillis();
		String registrationId = HeaderUtil.getHeaderValue(exchange, CLIENT_REGISTRATION_ID_HEADER);
		log.info("Routing request {} {} for client registration {}", exchange.getRequest().getMethod(),
				exchange.getRequest().getURI(), registrationId);
		return chain.filter(exchange).doFinally(signalType -> {
			long durationMillis = System.currentTimeMillis() - startTimeMillis;
			log.info("Completed request {} {} for client registration {} with status {} in {} ms",
					exchange.getRequest().getMethod(), exchange.getRequest().getURI(), registrationId,
					exchange.getResponse().getStatusCode(), durationMillis);
		});
	}
}

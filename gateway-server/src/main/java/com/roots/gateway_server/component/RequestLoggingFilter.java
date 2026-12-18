package com.roots.gateway_server.component;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

@Slf4j
@Order(1)
@Component
public class RequestLoggingFilter implements GlobalFilter {
	@Override
	public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
		long startTimeMillis = System.currentTimeMillis();
		log.info("Routing request {} {}", exchange.getRequest().getMethod(), exchange.getRequest().getURI());
		return chain.filter(exchange).doFinally(signalType -> {
			long durationMillis = System.currentTimeMillis() - startTimeMillis;
			log.info("Completed request {} {} with status {} in {} ms", exchange.getRequest().getMethod(), exchange.getRequest().getURI(), exchange.getResponse().getStatusCode(), durationMillis);
		});
	}
}

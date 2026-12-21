package com.roots.gateway_server.util;

import org.springframework.web.server.ServerWebExchange;

public final class HeaderUtil {
	private HeaderUtil() {
	}

	public static String getHeaderValue(ServerWebExchange exchange, String headerName) {
		String headerValue = exchange.getRequest().getHeaders().getFirst(headerName);
		if (headerValue != null) {
			headerValue = headerValue.replaceAll("[\\p{Cntrl}\\u2028\\u2029]", "?");
		}
		return headerValue;
	}
}

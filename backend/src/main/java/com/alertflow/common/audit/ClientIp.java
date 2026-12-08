package com.alertflow.common.audit;

import jakarta.servlet.http.HttpServletRequest;

/**
 * İstemcinin IP adresi. Nginx arkasında {@code server.forward-headers-strategy=native} sayesinde
 * {@code X-Forwarded-For} değeri {@link HttpServletRequest#getRemoteAddr()} üzerinden gelir (PRD 16).
 */
public final class ClientIp {

	private ClientIp() {
	}

	public static String of(HttpServletRequest request) {
		if (request == null) {
			return null;
		}
		String ip = request.getRemoteAddr();
		return (ip != null && ip.length() > 45) ? ip.substring(0, 45) : ip;
	}

}

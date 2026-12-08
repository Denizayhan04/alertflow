package com.alertflow.support;

import jakarta.servlet.http.Cookie;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Tarayıcı gibi davranan MockMvc sarmalayıcısı: oturumu ve {@code XSRF-TOKEN} çerezini taşır, durum değiştiren
 * isteklerde {@code X-XSRF-TOKEN} başlığını ekler (IF-12).
 */
public class Browser {

	private final MockMvc mvc;

	private MockHttpSession session;

	private String xsrf;

	private String remoteAddr = "203.0.113.10";

	public Browser(MockMvc mvc) {
		this.mvc = mvc;
	}

	public Browser from(String ip) {
		this.remoteAddr = ip;
		return this;
	}

	public MvcResult get(String url) throws Exception {
		return perform(MockMvcRequestBuilders.get(url));
	}

	public MvcResult postJson(String url, String json) throws Exception {
		if (this.xsrf == null) {
			get("/api/v1/auth/me");
		}
		return postJsonWithoutCsrf(url, json, true);
	}

	public MvcResult put(String url, String json) throws Exception {
		return send(MockMvcRequestBuilders.put(url).contentType(MediaType.APPLICATION_JSON).content(json));
	}

	public MvcResult patch(String url, String json) throws Exception {
		return send(MockMvcRequestBuilders.patch(url).contentType(MediaType.APPLICATION_JSON).content(json));
	}

	public MvcResult delete(String url) throws Exception {
		return send(MockMvcRequestBuilders.delete(url));
	}

	private MvcResult send(MockHttpServletRequestBuilder builder) throws Exception {
		if (this.xsrf == null) {
			get("/api/v1/auth/me");
		}
		return perform(builder.header("X-XSRF-TOKEN", this.xsrf));
	}

	public MvcResult postJsonWithoutCsrf(String url, String json, boolean sendToken) throws Exception {
		MockHttpServletRequestBuilder builder = post(url).contentType(MediaType.APPLICATION_JSON).content(json);
		if (sendToken && this.xsrf != null) {
			builder.header("X-XSRF-TOKEN", this.xsrf).cookie(new Cookie("XSRF-TOKEN", this.xsrf));
		}
		return perform(builder);
	}

	public MvcResult login(String email, String password) throws Exception {
		return postJson("/api/v1/auth/login",
				"{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
	}

	private MvcResult perform(MockHttpServletRequestBuilder builder) throws Exception {
		builder.with(request -> {
			request.setRemoteAddr(this.remoteAddr);
			return request;
		});
		if (this.session != null) {
			builder.session(this.session);
		}
		if (this.xsrf != null) {
			builder.cookie(new Cookie("XSRF-TOKEN", this.xsrf));
		}
		MvcResult result = this.mvc.perform(builder).andReturn();
		MockHttpServletRequest request = result.getRequest();
		if (request.getSession(false) instanceof MockHttpSession s && !s.isInvalid()) {
			this.session = s;
		}
		else {
			this.session = null;
		}
		Cookie cookie = result.getResponse().getCookie("XSRF-TOKEN");
		if (cookie != null) {
			this.xsrf = (cookie.getMaxAge() == 0) ? null : cookie.getValue();
		}
		return result;
	}

	public String xsrf() {
		return this.xsrf;
	}

}

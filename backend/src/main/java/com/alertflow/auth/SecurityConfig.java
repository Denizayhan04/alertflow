package com.alertflow.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

import com.alertflow.admin.UserAccountService;
import com.alertflow.common.audit.AuditAction;
import com.alertflow.common.audit.AuditService;
import com.alertflow.common.config.AlertFlowProperties;
import com.alertflow.common.error.ErrorCode;
import com.alertflow.common.error.ErrorResponseWriter;

/**
 * URL düzeyinde yetkilendirme (PRD 8, SEC-3), oturum ve CSRF (IF-12). Alan düzeyindeki kontroller servislerdedir.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class SecurityConfig {

	private static final String SA = "SYSTEM_ADMIN";

	private static final String SUP = "SUPERVISOR";

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, AlertFlowProperties properties,
			ErrorResponseWriter errors, AuditService audit, UserAccountService users,
			SecurityContextRepository contextRepository, CsrfTokenRepository csrfTokenRepository) throws Exception {

		// SPA, çerezdeki ham değeri X-XSRF-TOKEN başlığında geri gönderir. İstek özniteliği adı null olduğunda
		// anahtar her istekte yüklenir ve çerez ilk yanıtta yazılır.
		CsrfTokenRequestAttributeHandler csrfHandler = new CsrfTokenRequestAttributeHandler();
		csrfHandler.setCsrfRequestAttributeName(null);

		http.csrf(csrf -> csrf.csrfTokenRepository(csrfTokenRepository)
			.csrfTokenRequestHandler(csrfHandler)
			.ignoringRequestMatchers("/api/v1/webhooks/**", "/api/v1/public/**"))
			.securityContext(sc -> sc.securityContextRepository(contextRepository))
			.sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
			.formLogin(f -> f.disable())
			.httpBasic(b -> b.disable())
			.logout(l -> l.disable())
			.requestCache(rc -> rc.disable())
			.addFilterBefore(new ActiveUserFilter(users), AuthorizationFilter.class)
			.authorizeHttpRequests(auth -> {
				auth.requestMatchers("/error").permitAll()
					.requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
					.requestMatchers(HttpMethod.POST, "/api/v1/auth/login", "/api/v1/auth/logout").permitAll()
					.requestMatchers("/api/v1/public/**", "/api/v1/webhooks/**").permitAll();
				if (properties.docsPublic()) {
					auth.requestMatchers("/api/docs", "/api/docs/**", "/swagger-ui/**").permitAll();
				}
				else {
					auth.requestMatchers("/api/docs", "/api/docs/**", "/swagger-ui/**").hasRole(SA);
				}
				auth.requestMatchers("/api/v1/admin/**").hasRole(SA)
					.requestMatchers("/api/v1/history/**").hasAnyRole(SA, SUP)
					.requestMatchers("/api/v1/**").authenticated()
					.anyRequest().denyAll();
			})
			.exceptionHandling(ex -> ex
				.authenticationEntryPoint((request, response, e) -> errors.write(response,
						ErrorCode.KIMLIK_DOGRULAMA_HATASI, "error.unauthenticated"))
				.accessDeniedHandler((request, response, e) -> {
					if (e instanceof CsrfException) {
						errors.write(response, ErrorCode.YETKISIZ, "error.csrf");
						return;
					}
					audit.recordCurrent(AuditAction.ACCESS_DENIED, request, "REQUEST",
							request.getMethod() + " " + request.getRequestURI());
					errors.write(response, ErrorCode.YETKISIZ, "error.forbidden");
				}));
		return http.build();
	}

	@Bean
	SecurityContextRepository securityContextRepository() {
		return new HttpSessionSecurityContextRepository();
	}

	@Bean
	CsrfTokenRepository csrfTokenRepository(AlertFlowProperties properties) {
		CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
		repository.setCookiePath("/");
		repository.setCookieCustomizer(cookie -> cookie.sameSite("Strict").secure(properties.security().cookieSecure()));
		return repository;
	}

	/** SEC-1: BCrypt, maliyet 12. */
	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder(12);
	}

}

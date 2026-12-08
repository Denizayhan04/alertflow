package com.alertflow.notification;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import com.alertflow.common.config.AlertFlowProperties;
import com.alertflow.common.error.Messages;

/**
 * E-posta gönderimi (IF-6, IF-13): UTF-8, HTML + düz metin. Şablonlar {@code templates/mail/<ad>.html|.txt}.
 * Transaction içindeyse gönderim commit sonrasına bırakılır; dış çağrı transaction içinde yapılmaz (PRD 16).
 */
@Service
public class MailService {

	private static final Logger log = LoggerFactory.getLogger(MailService.class);

	private final JavaMailSender sender;

	private final String from;

	private final String baseUrl;

	// SpringTemplateEngine: ifadeler SpEL ile çözülür (OGNL bağımlılığı yok).
	private final SpringTemplateEngine engine = new SpringTemplateEngine();

	public MailService(JavaMailSender sender, AlertFlowProperties properties) {
		this.sender = sender;
		this.from = properties.mailFrom();
		this.baseUrl = properties.baseUrl();
		this.engine.addTemplateResolver(resolver("*.html", TemplateMode.HTML, 1));
		this.engine.addTemplateResolver(resolver("*.txt", TemplateMode.TEXT, 2));
	}

	private static ClassLoaderTemplateResolver resolver(String pattern, TemplateMode mode, int order) {
		ClassLoaderTemplateResolver r = new ClassLoaderTemplateResolver();
		r.setPrefix("templates/mail/");
		r.setResolvablePatterns(java.util.Set.of(pattern));
		r.setTemplateMode(mode);
		r.setCharacterEncoding(StandardCharsets.UTF_8.name());
		r.setOrder(order);
		r.setCacheable(true);
		return r;
	}

	/** Şablonu doldurup gönderir; transaction varsa commit sonrasında. */
	public void send(String to, String subject, String template, Map<String, Object> variables) {
		Runnable task = () -> sendNow(to, subject, template, variables);
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					task.run();
				}
			});
		}
		else {
			task.run();
		}
	}

	public String link(String pathAndQuery) {
		return this.baseUrl + pathAndQuery;
	}

	private void sendNow(String to, String subject, String template, Map<String, Object> variables) {
		try {
			deliver(to, subject, template, variables);
		}
		catch (RuntimeException ex) {
			log.error("E-posta gönderilemedi: şablon={}", template, ex);
		}
	}

	/** Hemen gönderir; başarısızlıkta istisna atar (bildirim yeniden denemesi için, PRD 6.6). */
	public void deliver(String to, String subject, String template, Map<String, Object> variables) {
		deliver(to, subject, template, variables, Map.of());
	}

	/** Ek başlıklarla hemen gönderir (ör. List-Unsubscribe, FR-4.10.5). */
	public void deliver(String to, String subject, String template, Map<String, Object> variables,
			Map<String, String> headers) {
		try {
			Context context = new Context(Messages.TR);
			context.setVariables(variables);
			String html = this.engine.process(template + ".html", context);
			String text = this.engine.process(template + ".txt", context);
			MimeMessage message = this.sender.createMimeMessage();
			MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
			helper.setFrom(this.from);
			helper.setTo(to);
			helper.setSubject(subject);
			helper.setText(text, html);
			for (Map.Entry<String, String> h : headers.entrySet()) {
				message.addHeader(h.getKey(), h.getValue());
			}
			this.sender.send(message);
		}
		catch (jakarta.mail.MessagingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}

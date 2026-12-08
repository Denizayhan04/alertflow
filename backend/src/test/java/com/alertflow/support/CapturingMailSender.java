package com.alertflow.support;

import java.util.ArrayList;
import java.util.List;

import jakarta.mail.Message;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.Part;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/** SMTP'ye gitmeden gönderilen e-postaları biriktirir. */
public class CapturingMailSender extends JavaMailSenderImpl {

	public record Mail(String to, String subject, String text) {
	}

	private final List<Mail> sent = new ArrayList<>();

	@Override
	protected synchronized void doSend(MimeMessage[] messages, Object[] originals) {
		for (MimeMessage m : messages) {
			try {
				this.sent.add(new Mail(m.getRecipients(Message.RecipientType.TO)[0].toString(), m.getSubject(), text(m)));
			}
			catch (Exception ex) {
				throw new IllegalStateException(ex);
			}
		}
	}

	/** Sağlık kontrolü SMTP'ye bağlanmaya çalışmasın. */
	@Override
	public void testConnection() {
	}

	public synchronized List<Mail> sent() {
		return List.copyOf(this.sent);
	}

	public synchronized List<Mail> to(String address) {
		return this.sent.stream().filter(m -> m.to().equalsIgnoreCase(address)).toList();
	}

	public synchronized void clear() {
		this.sent.clear();
	}

	private static String text(Part part) throws Exception {
		Object content = part.getContent();
		if (content instanceof MimeMultipart mp) {
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < mp.getCount(); i++) {
				sb.append(text(mp.getBodyPart(i)));
			}
			return sb.toString();
		}
		return part.isMimeType("text/plain") ? (String) content : "";
	}

}

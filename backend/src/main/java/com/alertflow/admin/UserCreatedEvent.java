package com.alertflow.admin;

/** Yeni kullanıcı eklendi; {@code auth} etkinleştirme bağlantısını üretip e-postayla gönderir (FR-4.14.2). */
public record UserCreatedEvent(long userId) {

}

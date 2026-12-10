package com.goods.member.application.port;

public interface EmailSendPort {

    void send(String to, String subject, String body, boolean html);
}

package com.teamwell.backend.global.message;

public interface SmsSender {
    void send(String phoneNumber, String content);
}

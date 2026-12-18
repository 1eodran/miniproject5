package com.team14.re_view.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.MessageAttributeValue;

import java.time.Duration;
import java.util.Map;

// 운영자 이메일 알림: 비즈니스 이벤트를 SNS 토픽에 발행하고, 구독은 eventType 속성으로 골라 받는다.
// SNS_TOPIC_ARN이 없으면(로컬·테스트) 아무것도 보내지 않는다.
@Slf4j
@Service
public class SnsNotifier {
    private final String topicArn;
    private final SnsClient client;

    @Autowired
    public SnsNotifier(@Value("${SNS_TOPIC_ARN:}") String topicArn) {
        this(topicArn, topicArn.isBlank() ? null : SnsClient.builder()
                .region(Region.of(topicArn.split(":")[3])) // arn:aws:sns:{region}:{account}:{topic}
                .overrideConfiguration(c -> c.apiCallTimeout(Duration.ofSeconds(3)))
                .build());
    }

    SnsNotifier(String topicArn, SnsClient client) {
        this.topicArn = topicArn;
        this.client = client;
    }

    public void memberSignedUp(Long memberId) {
        publishAfterCommit("MEMBER_SIGNED_UP", "[re:view] New member",
                "새 회원이 가입했습니다. (회원 ID: " + memberId + ")");
    }

    public void bookCompleted(Long memberId, String title) {
        publishAfterCommit("BOOK_COMPLETED", "[re:view] Book completed",
                "회원 " + memberId + "님이 『" + title + "』을(를) 완독했습니다.");
    }

    // 롤백된 일은 알리지 않도록 커밋 뒤에 보내고, SNS가 실패해도 요청은 성공으로 둔다
    // shortcut: 커밋 직후 요청 스레드에서 보내 SNS가 느리면 응답이 최대 3초 늦어짐, 지연이 보이면 @Async로 분리
    private void publishAfterCommit(String eventType, String subject, String message) {
        if (client == null) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                publish(eventType, subject, message);
            }
        });
    }

    // SNS 제목(subject)은 ASCII만 허용되어 영문, 본문은 한글
    private void publish(String eventType, String subject, String message) {
        try {
            client.publish(r -> r.topicArn(topicArn).subject(subject).message(message)
                    .messageAttributes(Map.of("eventType",
                            MessageAttributeValue.builder().dataType("String").stringValue(eventType).build())));
        } catch (SdkException e) {
            log.warn("SNS 알림 발행 실패 (eventType={})", eventType, e);
        }
    }
}

package com.team14.re_view.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;

import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SnsNotifierTest {
    static final String TOPIC = "arn:aws:sns:ap-southeast-2:123456789012:re-view-events";
    SnsClient client = mock(SnsClient.class);
    SnsNotifier notifier = new SnsNotifier(TOPIC, client);

    @AfterEach
    void clear() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @SuppressWarnings("unchecked")
    PublishRequest published() {
        ArgumentCaptor<Consumer<PublishRequest.Builder>> captor = ArgumentCaptor.forClass(Consumer.class);
        verify(client).publish(captor.capture());
        PublishRequest.Builder builder = PublishRequest.builder();
        captor.getValue().accept(builder);
        return builder.build();
    }

    @Test
    void 커밋된_뒤에만_eventType_속성을_붙여_발행한다() {
        TransactionSynchronizationManager.initSynchronization();

        notifier.bookCompleted(1L, "데미안");
        verifyNoInteractions(client); // 아직 커밋 전

        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        PublishRequest request = published();
        assertThat(request.topicArn()).isEqualTo(TOPIC);
        assertThat(request.subject()).isEqualTo("[re:view] Book completed");
        assertThat(request.message()).contains("『데미안』");
        assertThat(request.messageAttributes().get("eventType").stringValue()).isEqualTo("BOOK_COMPLETED");
    }

    @Test
    void SNS가_실패해도_예외를_밖으로_던지지_않는다() {
        when(client.publish(any(Consumer.class))).thenThrow(SdkClientException.create("network"));
        TransactionSynchronizationManager.initSynchronization();

        notifier.memberSignedUp(5L);
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);

        assertThat(published().messageAttributes().get("eventType").stringValue()).isEqualTo("MEMBER_SIGNED_UP");
    }

    @Test
    void 토픽_ARN이_없으면_트랜잭션_밖에서도_아무것도_하지_않는다() {
        new SnsNotifier("").memberSignedUp(5L);
    }
}

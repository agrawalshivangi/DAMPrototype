package com.example.dam.consumers;

import com.example.dam.DamProperties;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/** Retry a failing message twice (1 s apart), then park it on the dead letter topic (assets.business.DLT). */
@Configuration
public class ConsumerConfig {
    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String> retryWithDeadLetterFactory(
            ConsumerFactory<String, String> consumerFactory, KafkaTemplate<String, String> template, DamProperties props) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, String>();
        factory.setConsumerFactory(consumerFactory);
        var sendToDeadLetterTopic = new DeadLetterPublishingRecoverer(template,
                (record, ex) -> new TopicPartition(props.topics().deadLetter(), record.partition()));
        var retryTwiceOneSecondApart = new FixedBackOff(1000L, 2);
        factory.setCommonErrorHandler(new DefaultErrorHandler(sendToDeadLetterTopic, retryTwiceOneSecondApart));
        return factory;
    }
}

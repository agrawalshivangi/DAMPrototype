package com.example.dam.events;

import com.example.dam.DamProperties;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopics {
    @Bean NewTopic rawTopic(DamProperties p) { return TopicBuilder.name(p.topics().raw()).partitions(3).replicas(1).build(); }
    @Bean NewTopic businessTopic(DamProperties p) { return TopicBuilder.name(p.topics().business()).partitions(3).replicas(1).build(); }
    @Bean NewTopic deadLetterTopic(DamProperties p) { return TopicBuilder.name(p.topics().deadLetter()).partitions(3).replicas(1).build(); }
}

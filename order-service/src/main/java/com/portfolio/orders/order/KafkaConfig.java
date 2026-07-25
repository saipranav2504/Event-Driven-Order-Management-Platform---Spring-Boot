package com.portfolio.orders.order;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

import static com.portfolio.orders.events.Topics.INVENTORY_FAILED;
import static com.portfolio.orders.events.Topics.INVENTORY_RESERVED;
import static com.portfolio.orders.events.Topics.ORDER_CREATED;
import static com.portfolio.orders.events.Topics.PAYMENT_FAILED;
import static com.portfolio.orders.events.Topics.PAYMENT_SUCCEEDED;

@Configuration
public class KafkaConfig {
    @Bean
    NewTopic orderCreatedTopic() {
        return TopicBuilder.name(ORDER_CREATED).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic inventoryReservedTopic() {
        return TopicBuilder.name(INVENTORY_RESERVED).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic inventoryFailedTopic() {
        return TopicBuilder.name(INVENTORY_FAILED).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic paymentSucceededTopic() {
        return TopicBuilder.name(PAYMENT_SUCCEEDED).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic paymentFailedTopic() {
        return TopicBuilder.name(PAYMENT_FAILED).partitions(3).replicas(1).build();
    }
}

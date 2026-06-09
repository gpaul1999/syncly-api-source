package com.syncly.synclyapisource.notification.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.amqp.support.converter.SimpleMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String ORDER_SYNC_QUEUE  = "syncly.order.sync.queue";
    public static final String ORDER_SYNC_DLQ    = "syncly.order.sync.dlq";
    public static final String ORDER_SYNC_EXCHANGE = "syncly.order.sync.exchange";
    public static final String DLX               = "syncly.dlx";
    public static final String ROUTING_KEY       = "order.sync";
    public static final String DLQ_ROUTING_KEY   = "order.sync.dead";

    @Bean
    DirectExchange orderSyncExchange() {
        return new DirectExchange(ORDER_SYNC_EXCHANGE, true, false);
    }

    @Bean
    DirectExchange deadLetterExchange() {
        return new DirectExchange(DLX, true, false);
    }

    @Bean
    Queue orderSyncQueue() {
        return QueueBuilder.durable(ORDER_SYNC_QUEUE)
                .withArgument("x-dead-letter-exchange", DLX)
                .withArgument("x-dead-letter-routing-key", DLQ_ROUTING_KEY)
                .build();
    }

    @Bean
    Queue orderSyncDlq() {
        return QueueBuilder.durable(ORDER_SYNC_DLQ).build();
    }

    @Bean
    Binding orderSyncBinding(Queue orderSyncQueue, DirectExchange orderSyncExchange) {
        return BindingBuilder.bind(orderSyncQueue).to(orderSyncExchange).with(ROUTING_KEY);
    }

    @Bean
    Binding dlqBinding(Queue orderSyncDlq, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(orderSyncDlq).to(deadLetterExchange).with(DLQ_ROUTING_KEY);
    }

    @Bean
    MessageConverter jsonMessageConverter() {
        return new org.springframework.amqp.support.converter.Jackson2JsonMessageConverter();
    }

    @Bean
    RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter converter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(converter);
        return template;
    }
}

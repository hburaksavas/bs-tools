package com.brsvs.mirage.config;

import com.brsvs.mirage.bean.MockBeanPostProcessor;
import com.brsvs.mirage.core.MockEngine;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;

/** Import only when bean interception is required. */
@Configuration(proxyBeanMethods = false)
public class MirageBeanConfiguration {
    @Bean public static MockBeanPostProcessor mirageBeanPostProcessor(Environment environment,
            ObjectProvider<MockEngine> engine, ObjectProvider<ObjectMapper> mapper) {
        MirageProperties properties = Binder.get(environment).bind("mirage", MirageProperties.class).orElseGet(MirageProperties::new);
        return new MockBeanPostProcessor(properties.getBeanNames(), engine, mapper);
    }
}
